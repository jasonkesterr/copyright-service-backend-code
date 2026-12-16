"""Loopback-only SPA gateway and isolated Stripe test peer. Never use in production."""
import hmac
import http.client
import json
import mimetypes
import os
from pathlib import Path
import secrets
import shutil
import subprocess
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlsplit, unquote

home = Path(__file__).resolve().parents[1]
root = home / 'back end code'
dist = (home / 'front end/dist').resolve()
sys.path.insert(0, str(root / 'scripts'))
from payment_fixture import loopback_processor

origin = 'http://127.0.0.1:4180'
state = root / 'local-data/local-intents.json'
lock = threading.RLock()


def persistent(peer):
    # New client secrets on restart. Only synthetic order state is retained.
    if state.exists():
        for item in json.loads(state.read_text()):
            ident = item['id']
            peer.orders[item['metadata']['orderId']] = ident
            item['client_secret'] = ident + '_secret_' + secrets.token_hex(16)
            peer.intents[ident] = item
            peer.reads[ident] = 0
    original = peer.handle

    def flush():
        tmp = state.with_suffix('.tmp')
        tmp.write_text(json.dumps([{k: v for k, v in i.items() if k != 'client_secret'}
                                   for i in peer.intents.values()]))
        tmp.replace(state)

    def handle(method, *args):
        with lock:
            result = original(method, *args)
            if method == 'POST' and result[0] == 200:
                flush()
            return result
    peer.handle = handle
    peer.flush = flush


class Gateway(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass  # request paths can contain invitation or OIDC codes

    def end_headers(self):
        self.send_header('Cache-Control', 'no-store')
        self.send_header('Referrer-Policy', 'no-referrer')
        self.send_header('X-Content-Type-Options', 'nosniff')
        self.send_header('Content-Security-Policy',
                         "default-src 'self'; connect-src 'self' http://127.0.0.1:9000; "
                         "style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; "
                         "font-src 'self' data:; frame-ancestors 'none'; object-src 'none'; base-uri 'none'")
        super().end_headers()

    def proxy(self, path, data, headers):
        conn = http.client.HTTPConnection('127.0.0.1', 8080, timeout=120)
        try:
            conn.request(self.command, path, body=data, headers=headers)
            response = conn.getresponse()
            self.send_response(response.status)
            for k, v in response.getheaders():
                if k.lower() not in ('transfer-encoding','connection','keep-alive','cache-control'):
                    self.send_header(k, v)
            self.end_headers()
            shutil.copyfileobj(response, self.wfile)
        finally:
            conn.close()

    def confirm(self, data):
        try:
            req = json.loads(data)
            peer = self.server.processor
            with lock:
                item = peer.intents[peer.orders[req['orderId']]]
                if item['status'] == 'canceled' or not hmac.compare_digest(item['client_secret'], req['secret']):
                    return self.send_error(403)
                item['status'] = 'succeeded'
                peer.flush()
                raw, signature = peer.event(item)
        except (ValueError, KeyError, TypeError):
            return self.send_error(400)
        self.proxy('/api/v1/webhooks/payment', raw, {'Content-Type':'application/json','Stripe-Signature':signature})

    def handle_request(self):
        if self.headers.get('Host') != '127.0.0.1:4180':
            return self.send_error(403)
        path = urlsplit(self.path).path
        mutation = self.command != 'GET'
        if mutation and self.headers.get('Origin') != origin:
            return self.send_error(403)
        length = self.headers.get('Content-Length', '0')
        if not length.isdigit() or len(length)>8 or int(length)>1048576 or 'Transfer-Encoding' in self.headers:
            return self.send_error(413)
        data = self.rfile.read(int(length)) if mutation else None
        if path == '/_local/confirm' and self.command == 'POST':
            return self.confirm(data)
        if path.startswith('/api/v1/'):
            if '/webhooks/' in path:
                return self.send_error(403)
            allowed = {'cookie','x-xsrf-token','content-type','x-request-id','idempotency-key','if-match','accept'}
            return self.proxy(self.path, data, {k:v for k,v in self.headers.items() if k.lower() in allowed})
        if mutation or path.startswith(('/actuator','/_local','/api/')):
            return self.send_error(404)
        file = (dist / unquote(path).lstrip('/')).resolve()
        if not file.is_relative_to(dist):
            return self.send_error(404)
        if not file.is_file():
            if file.suffix:
                return self.send_error(404)
            file = dist / 'index.html'
        self.send_response(200)
        self.send_header('Content-Type', mimetypes.guess_type(file)[0] or 'application/octet-stream')
        self.send_header('Content-Length',str(file.stat().st_size))
        self.end_headers()
        with file.open('rb') as stream:
            shutil.copyfileobj(stream,self.wfile)

    do_GET = do_POST = do_PATCH = do_DELETE = handle_request


def serve():
    os.umask(0o077)
    state.parent.mkdir(exist_ok=True)
    values = dict(line.split('=', 1) for line in (root / '.env').read_text().splitlines()
                  if '=' in line and not line.startswith('#'))
    env = {key: values[key] for key in ('DB_PASSWORD','OIDC_CLIENT_SECRET','SESSION_ENCRYPTION_KEY',
                                         'SIGNING_PASSWORD','AWS_ACCESS_KEY_ID','AWS_SECRET_ACCESS_KEY')}
    with loopback_processor() as (peer, base), ThreadingHTTPServer(('127.0.0.1',4180),Gateway) as server:
        persistent(peer)
        server.processor = peer
        env.update(PATH=os.environ['PATH'], SPRING_PROFILES_ACTIVE='local', DB_USER='copyright',
                   DB_URL='jdbc:postgresql://127.0.0.1:5432/copyright', AWS_REGION='eu-west-2',
                   AWS_EC2_METADATA_DISABLED='true', SIGNING_STORE='secrets/local.p12',
                   TSA_URL='http://127.0.0.1:8083/', TSA_TRUST_PEM='secrets/tsa/ca.crt',
                   STRIPE_SECRET_KEY=peer.key, STRIPE_WEBHOOK_SECRET=peer.signing)
        cmd = ['java','-XX:ActiveProcessorCount=1','-XX:+UseSerialGC','-Xmx640m','-XX:TieredStopAtLevel=1',
               '-jar','target/copyright-service-0.0.1-SNAPSHOT.jar','--spring.profiles.active=local',
               '--spring.config.location=classpath:/','--copyright.stripe.api-base='+base,
               '--copyright.stripe.live=false','--copyright.identity.return-paths=/,/dashboard',
               '--copyright.identity.callback-uri='+origin+'/api/v1/auth/oidc/callback',
               '--copyright.transfer.invitation-url='+origin+'/transfer']
        path = state.parent / 'web.log'
        with path.open('w') as log:
            process = subprocess.Popen(cmd,cwd=root,env=env,stdout=log,stderr=subprocess.STDOUT)
            try:
                for _ in range(300):
                    if process.poll() is not None:
                        raise SystemExit('Application stopped. See back end code/local-data/web.log')
                    if 'Started CopyrightServiceApplication in ' in path.read_text():
                        break
                    time.sleep(2)
                else:
                    raise SystemExit('Startup timed out')
                print('Local application ready at '+origin,flush=True)
                server.timeout = 2
                while process.poll() is None:
                    server.handle_request()
            except KeyboardInterrupt:
                pass
            finally:
                if process.poll() is None:
                    process.terminate()
                    process.wait(timeout=60)


if __name__ == '__main__':
    serve()
