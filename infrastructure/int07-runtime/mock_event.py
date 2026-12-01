from http.server import BaseHTTPRequestHandler, HTTPServer
from datetime import datetime, timedelta, timezone
import json
import re

class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        match = re.fullmatch(
            r"/internal/events/([0-9a-fA-F-]{36})",
            self.path
        )

        if not match:
            self.send_error(404)
            return

        event_id = match.group(1)

        response = {
            "id": event_id,
            "status": "ACTIVE",
            "endDate": (
                datetime.now(timezone.utc)
                + timedelta(days=7)
            ).strftime("%Y-%m-%dT%H:%M:%S")
        }

        data = json.dumps(response).encode()

        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

print("INT-07 Mock Event Service running on port 18084", flush=True)
HTTPServer(("127.0.0.1", 18084), Handler).serve_forever()
