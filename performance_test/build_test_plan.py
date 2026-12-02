#!/usr/bin/env python3
"""Builds the JMeter 5.6.3 test plan for the Yongdrel Gyenshog lottery platform (Lab 6 structure).

  python3 build_test_plan.py            -> "Lottery Test Plan - reference.jmx"            (final, fixed plan)
  python3 build_test_plan.py --as-specified
                                        -> debugging/Lottery Test Plan - v1 as specified.jmx

The v1 plan follows the first design literally and fails. See README.md, "Debugging":
  1. Authorization: Bearer ${token} in the plan-wide Header Manager -> login gets HTTP 401.
  2. eventId JSON Extractor takes the first event ($[0].id), which is a COMPLETED event -> 409.
  3. CSV Data Set at Thread Group level is read every loop -> with Recycle=False and
     Stop thread on EOF=True all users stop after 100 iterations in total.
The final plan fixes all three, in the test plan only. No application code is changed.

Thread Group settings are JMeter properties, so the same plan does the GUI validation run
(defaults: 1 user, 1 loop) and the non-GUI load runs (-Jthreads -Jrampup -Jduration -Jloops=-1).
"""
import sys
from pathlib import Path
from xml.sax.saxutils import escape

AS_SPECIFIED = "--as-specified" in sys.argv
# Switches for the user's own plan file (performance_test/Lottery Test Plan.jmx):
#   --auth-at-plan   Authorization header in the plan-wide Header Manager (the Lab 6 spec as written)
#   --csv-at-tg      CSV Data Set at Thread Group level (the Lab 6 spec as written)
#   --first-event    eventId = $[0].id
#   --fixed-threads  plain 1 user / 1 loop / no scheduler (nice in the GUI); run_load_test.sh rewrites it per run
#   --out=<file>     output file
def opt(name): return name in sys.argv
AUTH_AT_PLAN = AS_SPECIFIED or opt("--auth-at-plan")
CSV_AT_TG = AS_SPECIFIED or opt("--csv-at-tg")
FIRST_EVENT = AS_SPECIFIED or opt("--first-event")
FIXED_THREADS = opt("--fixed-threads")
OUT = next((a.split("=", 1)[1] for a in sys.argv if a.startswith("--out=")), None)
EVENT_NAME = "Lab6 perf test event"


def p(kind, name, value):
    return f'<{kind}Prop name="{name}">{escape(str(value))}</{kind}Prop>'


def el(tag, gui, test, name, body, children="", enabled=True):
    return (f'<{tag} guiclass="{gui}" testclass="{test}" testname="{escape(name)}" enabled="{str(enabled).lower()}">'
            f'{body}</{tag}><hashTree>{children}</hashTree>')


def headers(name, pairs):
    items = "".join(f'<elementProp name="" elementType="Header">{p("string","Header.name",k)}{p("string","Header.value",v)}</elementProp>'
                    for k, v in pairs)
    return el("HeaderManager", "HeaderPanel", "HeaderManager", name, f'<collectionProp name="HeaderManager.headers">{items}</collectionProp>')


def assertion(name, field, test_type, strings, msg):
    s = "".join(p("string", str(i), v) for i, v in enumerate(strings))
    return el("ResponseAssertion", "AssertionGui", "ResponseAssertion", name,
              f'<collectionProp name="Asserion.test_strings">{s}</collectionProp>'
              + p("string", "Assertion.custom_message", msg) + p("string", "Assertion.test_field", field)
              + p("bool", "Assertion.assume_success", "true" if field == "Assertion.response_code" else "false")
              + p("int", "Assertion.test_type", test_type))


def code_is(code):        # test_type 8 = Equals
    return assertion(f"Response Assertion: HTTP {code}", "Assertion.response_code", 8, [code], f"Expected HTTP {code}")


def body_contains(text, label):  # test_type 16 = Substring
    return assertion(f"Response Assertion: body contains {label}", "Assertion.response_data", 16, [text], f"Body should contain {label}")


def json_extractor(name, var, path, default="NOT_FOUND"):
    return el("JSONPostProcessor", "JSONPostProcessorGui", "JSONPostProcessor", name,
              p("string", "JSONPostProcessor.referenceNames", var) + p("string", "JSONPostProcessor.jsonPathExprs", path)
              + p("string", "JSONPostProcessor.match_numbers", "1") + p("string", "JSONPostProcessor.defaultValues", default))


def http(name, method, path, children, body=None):
    if body is None:
        args = ('<elementProp name="HTTPsampler.Arguments" elementType="Arguments" guiclass="HTTPArgumentsPanel" '
                'testclass="Arguments" testname="User Defined Variables" enabled="true"><collectionProp name="Arguments.arguments"/></elementProp>')
    else:
        args = ('<elementProp name="HTTPsampler.Arguments" elementType="Arguments"><collectionProp name="Arguments.arguments">'
                '<elementProp name="" elementType="HTTPArgument">' + p("bool", "HTTPArgument.always_encode", "false")
                + p("string", "Argument.value", body) + p("string", "Argument.metadata", "=") + '</elementProp></collectionProp></elementProp>')
    return el("HTTPSamplerProxy", "HttpTestSampleGui", "HTTPSamplerProxy", name,
              p("bool", "HTTPSampler.postBodyRaw", "false" if body is None else "true") + args
              + p("string", "HTTPSampler.domain", "") + p("string", "HTTPSampler.port", "") + p("string", "HTTPSampler.protocol", "")
              + p("string", "HTTPSampler.path", path) + p("string", "HTTPSampler.method", method)
              + p("bool", "HTTPSampler.follow_redirects", "false") + p("bool", "HTTPSampler.use_keepalive", "true"),
              children)


def listener(gui, name, filename="", enabled=True, response_data=False):
    on = ["time", "latency", "timestamp", "success", "label", "code", "message", "threadName", "dataType", "assertions",
          "subresults", "fieldNames", "bytes", "sentBytes", "url", "threadCounts", "idleTime", "connectTime",
          "saveAssertionResultsFailureMessage"]
    flag = ["responseData", "samplerData", "requestHeaders", "responseHeaders"]
    off = ["encoding", "xml", "responseDataOnError", "hostname", "sampleCount"]
    cfg = ("".join(f"<{f}>true</{f}>" for f in on) + "".join(f"<{f}>{str(response_data).lower()}</{f}>" for f in flag)
           + "".join(f"<{f}>{'true' if (f == 'xml' and response_data) else 'false'}</{f}>" for f in off))
    return el("ResultCollector", gui, "ResultCollector", name,
              p("bool", "ResultCollector.error_logging", "false")
              + f'<objProp><name>saveConfig</name><value class="SampleSaveConfiguration">{cfg}<assertionsResultsToSave>0</assertionsResultsToSave></value></objProp>'
              + p("string", "filename", filename), enabled=enabled)


csv = el("CSVDataSet", "TestBeanGUI", "CSVDataSet", "CSV Data Set Config: test_data.csv",
         p("string", "filename", "test_data.csv") + p("string", "fileEncoding", "UTF-8") + p("string", "variableNames", "email,password")
         + p("bool", "ignoreFirstLine", "true") + p("string", "delimiter", ",") + p("bool", "quotedData", "false")
         + p("bool", "recycle", "false") + p("bool", "stopThread", "true") + p("string", "shareMode", "shareMode.all"))

login = http("POST Login", "POST", "/api/auth/login",
             code_is(200) + json_extractor("JSON Extractor: token", "token", "$.accessToken") + ("" if CSV_AT_TG else csv),
             body='{"email":"${email}","password":"${password}"}')
once_only = el("OnceOnlyController", "OnceOnlyControllerGui", "OnceOnlyController", "Once Only Controller (login once per user)", "", login)

event_path = "$[0].id" if FIRST_EVENT else "$[?(@.title == '${eventName}')].id"
workflow = (
    ("" if AUTH_AT_PLAN else headers("HTTP Header Manager: Authorization", [("Authorization", "Bearer ${token}")]))
    + el("DurationAssertion", "DurationAssertionGui", "DurationAssertion", "Duration Assertion: 1000 ms",
         p("string", "DurationAssertion.duration", "1000"))
    + http("GET List lottery events", "GET", "/api/events/published",
           code_is(200) + body_contains("${eventName}", "test event name") + json_extractor("JSON Extractor: eventId", "eventId", event_path))
    + http("GET View event", "GET", "/api/events/published/${eventId}", code_is(200) + body_contains("${eventId}", "${eventId}"))
    + http("GET Ticket availability", "GET", "/api/ticket-inventory/events/${eventId}/availability", code_is(200) + body_contains("available", "available"))
    + http("POST Reserve ticket", "POST", "/api/ticket-inventory/reservations",
           el("UserParameters", "UserParametersGui", "UserParameters", "User Parameters: new idempotency key",
              '<collectionProp name="UserParameters.names">' + p("string", "0", "idemKey") + '</collectionProp>'
              '<collectionProp name="UserParameters.thread_values"><collectionProp name="1">' + p("string", "0", "${__UUID()}")
              + '</collectionProp></collectionProp>' + p("bool", "UserParameters.per_iteration", "true"))
           + headers("HTTP Header Manager: Idempotency-Key", [("Idempotency-Key", "${idemKey}")])
           + code_is(201) + body_contains("RESERVED", "RESERVED"),
           body='{"eventId":"${eventId}","quantity":1,"idempotencyKey":"${idemKey}"}')
)
transaction = el("TransactionController", "TransactionControllerGui", "TransactionController", "Ticket Purchase Workflow",
                 p("bool", "TransactionController.parent", "false") + p("bool", "TransactionController.includeTimers", "false"),
                 workflow)

thread_group = el("ThreadGroup", "ThreadGroupGui", "ThreadGroup", "Thread Group: students",
                  p("string", "ThreadGroup.on_sample_error", "continue")
                  + '<elementProp name="ThreadGroup.main_controller" elementType="LoopController" guiclass="LoopControlPanel" testclass="LoopController" testname="Loop Controller" enabled="true">'
                  + p("bool", "LoopController.continue_forever", "false") + p("string", "LoopController.loops", "1" if FIXED_THREADS else "${__P(loops,1)}") + '</elementProp>'
                  + p("string", "ThreadGroup.num_threads", "1" if FIXED_THREADS else "${__P(threads,1)}")
                  + p("string", "ThreadGroup.ramp_time", "1" if FIXED_THREADS else "${__P(rampup,1)}")
                  + p("bool", "ThreadGroup.scheduler", "false" if FIXED_THREADS else "true")
                  + p("string", "ThreadGroup.duration", "" if FIXED_THREADS else "${__P(duration,60)}")
                  + p("string", "ThreadGroup.delay", "0") + p("bool", "ThreadGroup.same_user_on_next_iteration", "true"),
                  (csv if CSV_AT_TG else "") + once_only + transaction)

udv_items = [("protocol", "http"), ("host", "localhost"), ("port", "8080"), ("eventName", EVENT_NAME)]
udv = "".join(f'<elementProp name="{k}" elementType="Argument">{p("string","Argument.name",k)}{p("string","Argument.value",v)}{p("string","Argument.metadata","=")}</elementProp>'
              for k, v in udv_items)

plan_children = (
    el("ConfigTestElement", "HttpDefaultsGui", "ConfigTestElement", "HTTP Request Defaults",
       '<elementProp name="HTTPsampler.Arguments" elementType="Arguments" guiclass="HTTPArgumentsPanel" testclass="Arguments" testname="User Defined Variables" enabled="true"><collectionProp name="Arguments.arguments"/></elementProp>'
       + p("string", "HTTPSampler.protocol", "${protocol}") + p("string", "HTTPSampler.domain", "${host}") + p("string", "HTTPSampler.port", "${port}")
       + p("string", "HTTPSampler.connect_timeout", "5000") + p("string", "HTTPSampler.response_timeout", "10000")
       + p("string", "HTTPSampler.implementation", "HttpClient4"))
    + headers("HTTP Header Manager", [("Content-Type", "application/json")] + ([("Authorization", "Bearer ${token}")] if AUTH_AT_PLAN else []))
    + el("ConstantTimer", "ConstantTimerGui", "ConstantTimer", "Constant Timer: 500 ms think time", p("string", "ConstantTimer.delay", "500"))
    + thread_group
    + listener("ViewResultsFullVisualizer", "View Results Tree", filename="${__P(vrt.file,)}", response_data=True)
    + listener("SummaryReport", "Summary Report")
)

plan = ('<?xml version="1.0" encoding="UTF-8"?>\n<jmeterTestPlan version="1.2" properties="5.0" jmeter="5.6.3"><hashTree>'
        + el("TestPlan", "TestPlanGui", "TestPlan", "Lottery Test Plan",
             p("string", "TestPlan.comments", "SWE302 - Yongdrel Gyenshog. All requests go through the API Gateway on port 8080.")
             + p("bool", "TestPlan.functional_mode", "false") + p("bool", "TestPlan.tearDown_on_shutdown", "true")
             + p("bool", "TestPlan.serialize_threadgroups", "false")
             + '<elementProp name="TestPlan.user_defined_variables" elementType="Arguments" guiclass="ArgumentsPanel" testclass="Arguments" testname="User Defined Variables" enabled="true">'
             + f'<collectionProp name="Arguments.arguments">{udv}</collectionProp></elementProp>',
             plan_children)
        + '</hashTree></jmeterTestPlan>\n')

here = Path(__file__).parent
out = Path(OUT) if OUT else (here / "debugging" / "Lottery Test Plan - v1 as specified.jmx" if AS_SPECIFIED else here / "Lottery Test Plan - reference.jmx")
out.parent.mkdir(exist_ok=True)
out.write_text(plan, encoding="utf-8")
print("wrote", out)
