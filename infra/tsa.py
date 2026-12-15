"""Loopback development authority. Requests are serialized to protect OpenSSL's serial counter."""
from http.server import BaseHTTPRequestHandler, HTTPServer
import subprocess
class Timestamp(BaseHTTPRequestHandler):
 def do_POST(self):
  size=int(self.headers.get('Content-Length',0))
  if size<1 or size>65536 or self.path!='/':return self.send_error(400)
  result=subprocess.run(['openssl','ts','-reply','-config','/tsa/tsa.cnf','-queryfile','/dev/stdin'],input=self.rfile.read(size),capture_output=True,timeout=10)
  if result.returncode:return self.send_error(400)
  self.send_response(200)
  self.send_header('Content-Type','application/timestamp-reply')
  self.end_headers()
  self.wfile.write(result.stdout)
HTTPServer(('0.0.0.0',8083),Timestamp).serve_forever()
