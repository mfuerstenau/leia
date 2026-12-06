"""A minimal stdio MCP client for FigCraft's headless MCP server (tools/figcraft/README.md).

Each Client is one headless session: a document lives only as long as it, unless it is saved.
"""

import json
import os
import subprocess
import tempfile

REPO = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
CLI = os.path.join(REPO, "tools", "figcraft", "figcraft-cli")
COMMAND = [CLI, "mcp", "--headless",
           "--automation-read-root", REPO,
           "--automation-write-root", os.path.join(REPO, "design")]


class ToolError(Exception):
    pass


class Client:
    def __init__(self):
        self.log = open(os.path.join(tempfile.gettempdir(), "figcraft-mcp.log"), "w")
        self.process = subprocess.Popen(COMMAND, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                        stderr=self.log, text=True)
        self.last_id = 0
        self.request("initialize", {"protocolVersion": "2025-06-18", "capabilities": {},
                                    "clientInfo": {"name": "leia-egui-design", "version": "0"}})
        self.send({"jsonrpc": "2.0", "method": "notifications/initialized"})

    def send(self, message):
        self.process.stdin.write(json.dumps(message) + "\n")
        self.process.stdin.flush()

    def request(self, method, params):
        self.last_id += 1
        self.send({"jsonrpc": "2.0", "id": self.last_id, "method": method, "params": params})
        while True:
            line = self.process.stdout.readline()
            if not line:
                raise ToolError("the server closed; see " + self.log.name)
            message = json.loads(line)
            if message.get("id") == self.last_id:
                if "error" in message:
                    raise ToolError(json.dumps(message["error"]))
                return message["result"]

    def tool(self, tool_name, **arguments):
        """Calls a tool and answers its first text content as JSON where it is JSON."""
        result = self.request("tools/call", {"name": tool_name, "arguments": arguments})
        texts = [item["text"] for item in result.get("content", []) if item.get("type") == "text"]
        if result.get("isError"):
            raise ToolError(f"{tool_name}: {' '.join(texts)}")
        if not texts:
            return None
        try:
            return json.loads(texts[0])
        except json.JSONDecodeError:
            return texts[0]

    def close(self):
        self.process.stdin.close()
        self.process.wait(timeout=30)
