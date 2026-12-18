"""Servidor de token local só para a demonstração: devolve um JWT de desenvolvimento do usuário temporário para o PDV.
Evita mexer nos secrets dos clients de loja já provisionados. Uso: S=<pasta> python token_stub.py (porta 18082)."""
import json, os, threading
from http.server import BaseHTTPRequestHandler, HTTPServer
import api

S = os.environ['S']
SENHA = open(S + '/e2e.pw').read().strip()


class H(BaseHTTPRequestHandler):
    def do_POST(self):
        self.rfile.read(int(self.headers.get('Content-Length') or 0))
        r = api.login('e2e.fluxo', SENHA)
        corpo = json.dumps({'access_token': r['accessToken'], 'token_type': 'Bearer', 'expires_in': 900}).encode()
        self.send_response(200); self.send_header('Content-Type', 'application/json'); self.send_header('Content-Length', str(len(corpo))); self.end_headers(); self.wfile.write(corpo)

    def log_message(self, *a):
        pass


HTTPServer(('127.0.0.1', 18082), H).serve_forever()
