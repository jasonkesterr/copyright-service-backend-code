#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
umask 077
if [[ ! -e .env ]]; then
  python3 - <<'PY'
import secrets,base64,pathlib
s=pathlib.Path('.env.example').read_text()
keys=['DB_PASSWORD','KC_ADMIN_PASSWORD','OIDC_CLIENT_SECRET','SESSION_ENCRYPTION_KEY','AWS_ACCESS_KEY_ID','AWS_SECRET_ACCESS_KEY','SIGNING_PASSWORD','STRIPE_SECRET_KEY','STRIPE_WEBHOOK_SECRET']
with open('.env','x') as f:
 for line in s.splitlines():
  if line.startswith('# For prod'):break
  key=line.partition('=')[0]
  if key in keys:
   v=base64.b64encode(secrets.token_bytes(32)).decode() if key=='SESSION_ENCRYPTION_KEY' else secrets.token_hex(16)
   if key.startswith('STRIPE_'):v='unconfigured_'+v
   line=key+'='+v
  print(line,file=f)
PY
fi
set -a
source .env
set +a
mkdir -p secrets/tsa
if [[ ! -s secrets/local.p12 ]]; then
 keytool -genkeypair -keyalg RSA -keysize 3072 -alias local -dname 'CN=Local test certificate' -storetype PKCS12 -keystore secrets/local.p12 -storepass:env SIGNING_PASSWORD -validity 365
fi
if [[ ! -s secrets/tsa/signer.crt ]]; then
 openssl req -x509 -newkey rsa:3072 -nodes -days 365 -subj '/CN=Local timestamp CA' -keyout secrets/ca.key -out secrets/tsa/ca.crt -addext 'basicConstraints=critical,CA:TRUE' 2>/dev/null
 openssl req -new -newkey rsa:3072 -nodes -subj '/CN=Local TSA' -keyout secrets/tsa/signer.key -out secrets/signer.csr 2>/dev/null
 printf '%s\n' 'basicConstraints=critical,CA:FALSE' 'keyUsage=critical,digitalSignature' 'extendedKeyUsage=critical,timeStamping' > secrets/tsa.ext
 openssl x509 -req -in secrets/signer.csr -CA secrets/tsa/ca.crt -CAkey secrets/ca.key -CAcreateserial -out secrets/tsa/signer.crt -days 365 -extfile secrets/tsa.ext
 printf '01\n' > secrets/tsa/serial
fi
cp infra/tsa.cnf secrets/tsa/tsa.cnf
printf '%s\n' 'Local secrets prepared. Configure Stripe test keys in .env for external test payments.'
