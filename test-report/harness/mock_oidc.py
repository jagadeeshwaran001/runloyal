import json, sys, time, os
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from cryptography.hazmat.primitives.asymmetric import rsa
from cryptography.hazmat.primitives import serialization
import jwt
from jwt.algorithms import RSAAlgorithm

PORT = 19000
ISSUER = f"http://localhost:{PORT}/oauth2/default"
KEY_PATH = "/tmp/rl-test/key.pem"

if os.path.exists(KEY_PATH):
    key = serialization.load_pem_private_key(open(KEY_PATH, "rb").read(), password=None)
else:
    key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
    open(KEY_PATH, "wb").write(key.private_bytes(
        serialization.Encoding.PEM, serialization.PrivateFormat.PKCS8, serialization.NoEncryption()))

jwk = json.loads(RSAAlgorithm.to_jwk(key.public_key()))
jwk.update({"kid": "test-kid", "use": "sig", "alg": "RS256"})


def mint(sub, exp_in=3600):
    now = int(time.time())
    return jwt.encode({"iss": ISSUER, "sub": sub, "aud": "api://default", "iat": now, "exp": now + exp_in},
                      key, algorithm="RS256", headers={"kid": "test-kid"})


class H(BaseHTTPRequestHandler):
    def log_message(self, *a):
        pass

    def _json(self, obj):
        body = json.dumps(obj).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        if self.path.endswith("/.well-known/openid-configuration") or self.path.endswith("/.well-known/oauth-authorization-server"):
            self._json({"issuer": ISSUER, "jwks_uri": f"{ISSUER}/v1/keys",
                        "authorization_endpoint": f"{ISSUER}/v1/authorize", "token_endpoint": f"{ISSUER}/v1/token",
                        "subject_types_supported": ["public"], "id_token_signing_alg_values_supported": ["RS256"],
                        "response_types_supported": ["code"]})
        elif self.path.endswith("/v1/keys"):
            self._json({"keys": [jwk]})
        elif self.path.startswith("/mint/"):
            self._json({"token": mint(self.path.split("/mint/")[1])})
        elif self.path.startswith("/storage/"):
            from urllib.parse import unquote
            sub = unquote(self.path.split("/storage/")[1])
            now = int(time.time())
            at = mint(sub, 3600 * 4)
            idt = jwt.encode({"iss": ISSUER, "sub": sub, "aud": "test-client", "iat": now, "exp": now + 3600 * 4,
                              "email": sub, "name": sub}, key, algorithm="RS256", headers={"kid": "test-kid"})
            self._json({
                "accessToken": {"accessToken": at, "claims": {"sub": sub, "iss": ISSUER}, "expiresAt": now + 3600 * 4,
                                "tokenType": "Bearer", "scopes": ["openid", "profile", "email"],
                                "authorizeUrl": ISSUER + "/v1/authorize", "userinfoUrl": ISSUER + "/v1/userinfo"},
                "idToken": {"idToken": idt, "claims": {"sub": sub, "iss": ISSUER, "aud": "test-client", "name": sub, "email": sub},
                            "expiresAt": now + 3600 * 4, "scopes": ["openid", "profile", "email"],
                            "authorizeUrl": ISSUER + "/v1/authorize", "issuer": ISSUER, "clientId": "test-client"}})
        else:
            self.send_response(404)
            self.end_headers()


if __name__ == "__main__":
    ThreadingHTTPServer(("0.0.0.0", PORT), H).serve_forever()
