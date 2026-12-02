#!/usr/bin/env python3
"""Generates lottery-test-plan.jmx (Apache JMeter 5.6.3, core elements only, no plugins).

One test plan, six thread groups. Each thread group's user count is a JMeter property that
defaults to 0, so a run only starts the scenario you switch on:

  Baseline : -Jbaseline.threads=1                      1 user, 120 s
  Load     : -Jload.threads=50                         50 users, 60 s ramp-up + 300 s steady
  Stress   : -Jstress.step1=50 -Jstress.step2=50 -Jstress.step3=100 -Jstress.step4=200
             step groups start 120 s apart, so active users go 50 -> 100 -> 200 -> 400

Every virtual user repeats one student visit: log in, list events, open the test event,
check ticket availability, reserve one ticket. Think time 0.5-1.5 s between requests.
"""
from xml.sax.saxutils import escape
from pathlib import Path


def prop(kind, name, value):
    return f'<{kind}Prop name="{name}">{escape(str(value))}</{kind}Prop>'


def header_manager(name, headers):
    items = "".join(
        f'<elementProp name="" elementType="Header">{prop("string", "Header.name", k)}'
        f'{prop("string", "Header.value", v)}</elementProp>' for k, v in headers)
    return (f'<HeaderManager guiclass="HeaderPanel" testclass="HeaderManager" testname="{name}" enabled="true">'
            f'<collectionProp name="HeaderManager.headers">{items}</collectionProp></HeaderManager><hashTree/>')


def status_assertion(code):
    return (f'<ResponseAssertion guiclass="AssertionGui" testclass="ResponseAssertion" '
            f'testname="Assert HTTP {code}" enabled="true">'
            f'<collectionProp name="Asserion.test_strings">{prop("string", "0", code)}</collectionProp>'
            + prop("string", "Assertion.custom_message", f"Expected HTTP {code}")
            + prop("string", "Assertion.test_field", "Assertion.response_code")
            + prop("bool", "Assertion.assume_success", "true")   # let the assertion decide pass/fail
            + prop("int", "Assertion.test_type", 8)               # 8 = Equals
            + '</ResponseAssertion><hashTree/>')


def sampler(name, method, path, expected, body=None, children=""):
    args = ""
    if body is not None:
        args = ('<elementProp name="HTTPsampler.Arguments" elementType="Arguments"><collectionProp name="Arguments.arguments">'
                '<elementProp name="" elementType="HTTPArgument">'
                + prop("bool", "HTTPArgument.always_encode", "false")
                + prop("string", "Argument.value", body)
                + prop("string", "Argument.metadata", "=")
                + '</elementProp></collectionProp></elementProp>')
    else:
        args = ('<elementProp name="HTTPsampler.Arguments" elementType="Arguments" guiclass="HTTPArgumentsPanel" '
                'testclass="Arguments" enabled="true"><collectionProp name="Arguments.arguments"/></elementProp>')
    return (f'<HTTPSamplerProxy guiclass="HttpTestSampleGui" testclass="HTTPSamplerProxy" testname="{name}" enabled="true">'
            + prop("bool", "HTTPSampler.postBodyRaw", "true" if body is not None else "false")
            + args
            + prop("string", "HTTPSampler.path", path)
            + prop("string", "HTTPSampler.method", method)
            + prop("bool", "HTTPSampler.follow_redirects", "false")
            + prop("bool", "HTTPSampler.use_keepalive", "true")
            + '</HTTPSamplerProxy><hashTree>' + status_assertion(expected) + children + '</hashTree>')


AUTH = [("Authorization", "Bearer ${token}")]

JOURNEY = "".join([
    sampler("01 Login", "POST", "/api/auth/login", 200,
            body='{"email":"${email}","password":"${password}"}',
            children=('<JSONPostProcessor guiclass="JSONPostProcessorGui" testclass="JSONPostProcessor" '
                      'testname="Extract accessToken" enabled="true">'
                      + prop("string", "JSONPostProcessor.referenceNames", "token")
                      + prop("string", "JSONPostProcessor.jsonPathExprs", "$.accessToken")
                      + prop("string", "JSONPostProcessor.match_numbers", "1")
                      + prop("string", "JSONPostProcessor.defaultValues", "NO_TOKEN")
                      + '</JSONPostProcessor><hashTree/>')),
    sampler("02 List lottery events", "GET", "/api/events/published", 200,
            children=header_manager("Bearer token", AUTH)),
    sampler("03 View event", "GET", "/api/events/published/${eventId}", 200,
            children=header_manager("Bearer token", AUTH)),
    sampler("04 Ticket availability", "GET", "/api/ticket-inventory/events/${eventId}/availability", 200,
            children=header_manager("Bearer token", AUTH)),
    sampler("05 Reserve ticket", "POST", "/api/ticket-inventory/reservations", 201,
            body='{"eventId":"${eventId}","quantity":1,"idempotencyKey":"perf-${__UUID()}"}',
            children=header_manager("Bearer token + Idempotency-Key", AUTH + [("Idempotency-Key", "perf-${__UUID()}")])),
])


def thread_group(name, threads_expr, ramp, duration, delay, comment):
    return (f'<ThreadGroup guiclass="ThreadGroupGui" testclass="ThreadGroup" testname="{name}" enabled="true">'
            + prop("string", "TestPlan.comments", comment)
            # if login fails there is no token, so skip the rest of this visit
            + prop("string", "ThreadGroup.on_sample_error", "startnextloop")
            + '<elementProp name="ThreadGroup.main_controller" elementType="LoopController" guiclass="LoopControlPanel" '
              'testclass="LoopController" testname="Loop Controller" enabled="true">'
            + prop("bool", "LoopController.continue_forever", "false")
            + prop("int", "LoopController.loops", -1)
            + '</elementProp>'
            + prop("string", "ThreadGroup.num_threads", threads_expr)
            + prop("string", "ThreadGroup.ramp_time", ramp)
            + prop("bool", "ThreadGroup.scheduler", "true")
            + prop("string", "ThreadGroup.duration", duration)
            + prop("string", "ThreadGroup.delay", delay)
            + prop("bool", "ThreadGroup.same_user_on_next_iteration", "true")
            + '</ThreadGroup><hashTree>' + JOURNEY + '</hashTree>')


def listener(gui, name):
    fields = ["time", "latency", "timestamp", "success", "label", "code", "message", "threadName",
              "dataType", "assertions", "subresults", "fieldNames", "bytes", "sentBytes", "url",
              "threadCounts", "idleTime", "connectTime", "saveAssertionResultsFailureMessage"]
    off = ["encoding", "responseData", "samplerData", "xml", "responseHeaders", "requestHeaders",
           "responseDataOnError", "hostname", "sampleCount"]
    cfg = "".join(f"<{f}>true</{f}>" for f in fields) + "".join(f"<{f}>false</{f}>" for f in off)
    return (f'<ResultCollector guiclass="{gui}" testclass="ResultCollector" testname="{name}" enabled="true">'
            + prop("bool", "ResultCollector.error_logging", "false")
            + f'<objProp><name>saveConfig</name><value class="SampleSaveConfiguration">{cfg}'
              '<assertionsResultsToSave>0</assertionsResultsToSave></value></objProp>'
            + prop("string", "filename", "") + '</ResultCollector><hashTree/>')


plan = (
    '<?xml version="1.0" encoding="UTF-8"?>\n'
    '<jmeterTestPlan version="1.2" properties="5.0" jmeter="5.6.3"><hashTree>'
    '<TestPlan guiclass="TestPlanGui" testclass="TestPlan" testname="Yongdrel Gyenshog - lottery performance test" enabled="true">'
    + prop("string", "TestPlan.comments",
           "SWE302 load and stress test. Targets: p95 < 1000 ms and error rate < 1%. Run non-GUI with run-scenario.sh.")
    + prop("bool", "TestPlan.functional_mode", "false")
    + prop("bool", "TestPlan.tearDown_on_shutdown", "true")
    + prop("bool", "TestPlan.serialize_threadgroups", "false")
    + '<elementProp name="TestPlan.user_defined_variables" elementType="Arguments" guiclass="ArgumentsPanel" '
      'testclass="Arguments" testname="User Defined Variables" enabled="true"><collectionProp name="Arguments.arguments">'
      '<elementProp name="eventId" elementType="Argument">'
    + prop("string", "Argument.name", "eventId") + prop("string", "Argument.value", "${__P(eventId,)}")
    + prop("string", "Argument.metadata", "=")
    + '</elementProp></collectionProp></elementProp></TestPlan><hashTree>'
    # HTTP Request Defaults: everything goes through the API Gateway
    + '<ConfigTestElement guiclass="HttpDefaultsGui" testclass="ConfigTestElement" testname="HTTP Request Defaults (API Gateway)" enabled="true">'
      '<elementProp name="HTTPsampler.Arguments" elementType="Arguments" guiclass="HTTPArgumentsPanel" testclass="Arguments" '
      'testname="User Defined Variables" enabled="true"><collectionProp name="Arguments.arguments"/></elementProp>'
    + prop("string", "HTTPSampler.domain", "${__P(host,localhost)}")
    + prop("string", "HTTPSampler.port", "${__P(port,8080)}")
    + prop("string", "HTTPSampler.protocol", "http")
    + prop("string", "HTTPSampler.connect_timeout", "5000")
    + prop("string", "HTTPSampler.response_timeout", "30000")
    + prop("string", "HTTPSampler.implementation", "HttpClient4")
    + '</ConfigTestElement><hashTree/>'
    + header_manager("HTTP Header Manager (JSON)", [("Content-Type", "application/json"), ("Accept", "application/json")])
    + '<CSVDataSet guiclass="TestBeanGUI" testclass="CSVDataSet" testname="CSV Data Set: test student accounts" enabled="true">'
    + prop("string", "filename", "data/users.csv") + prop("string", "fileEncoding", "UTF-8")
    + prop("string", "variableNames", "email,password") + prop("bool", "ignoreFirstLine", "true")
    + prop("string", "delimiter", ",") + prop("bool", "quotedData", "false") + prop("bool", "recycle", "true")
    + prop("bool", "stopThread", "false") + prop("string", "shareMode", "shareMode.all")
    + '</CSVDataSet><hashTree/>'
    + '<UniformRandomTimer guiclass="UniformRandomTimerGui" testclass="UniformRandomTimer" testname="Think time 0.5-1.5 s" enabled="true">'
    + prop("string", "ConstantTimer.delay", "500") + prop("string", "RandomTimer.range", "1000")
    + '</UniformRandomTimer><hashTree/>'
    + thread_group("Scenario 1 - Baseline (1 user, 2 min)", "${__P(baseline.threads,0)}", "0", "120", "0",
                   "Run with -Jbaseline.threads=1")
    + thread_group("Scenario 2 - Load (50 users, 60 s ramp-up, 5 min steady)", "${__P(load.threads,0)}", "60", "360", "0",
                   "Run with -Jload.threads=50")
    + thread_group("Scenario 3 - Stress step 1 (50 users)", "${__P(stress.step1,0)}", "30", "480", "0",
                   "Starts at 0 s. Active users 50.")
    + thread_group("Scenario 3 - Stress step 2 (+50 = 100 users)", "${__P(stress.step2,0)}", "30", "360", "120",
                   "Starts at 120 s. Active users 100.")
    + thread_group("Scenario 3 - Stress step 3 (+100 = 200 users)", "${__P(stress.step3,0)}", "30", "240", "240",
                   "Starts at 240 s. Active users 200.")
    + thread_group("Scenario 3 - Stress step 4 (+200 = 400 users)", "${__P(stress.step4,0)}", "30", "120", "360",
                   "Starts at 360 s. Active users 400.")
    + listener("SummaryReport", "Summary Report")
    + listener("StatVisualizer", "Aggregate Report")
    + '</hashTree></hashTree></jmeterTestPlan>\n'
)

out = Path(__file__).with_name("lottery-test-plan.jmx")
out.write_text(plan, encoding="utf-8")
print("wrote", out)
