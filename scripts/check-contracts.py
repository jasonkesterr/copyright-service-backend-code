"""Low-cost, offline checks for the published HTTP contract. Does not start the app."""
from pathlib import Path
import csv
import json
import re
import sys

root = Path(__file__).resolve().parents[1]
source = Path(sys.argv[1]) if len(sys.argv) > 1 else root / "docs" / "contracts"


def rows(path):
    with path.open(encoding="utf-8-sig", newline="") as stream:
        return list(csv.DictReader(stream))


def check(value, message):
    if not value:
        raise ValueError(message)


catalogue = rows(source / "Copyright_API_Catalogue.xls")
types = rows(source / "Copyright_API_Schemas.csv")
matrix = rows(root / "API_TRACEABILITY_MATRIX.csv")
api = json.loads((root / "src/main/resources/static/openapi.json").read_text())
client = json.loads((root / "docs/Copyrights-UK.postman_collection.json").read_text())
schemas = api["components"]["schemas"]
check(len(catalogue) == len(matrix) == len(client["item"]) == 61, "Entry count mismatch")
check(len(types) == 26, "Unexpected schema inventory")
for entry in types:
    name = entry["Schema / type"]
    if name not in ("Primitive conventions", "Page<T>"):
        check(name in schemas, f"Missing schema {name}")


def references(obj):
    if isinstance(obj, list):
        for child in obj:
            references(child)
    elif isinstance(obj, dict):
        if "$ref" in obj:
            ref = obj["$ref"]
            check(ref.startswith("#/components/schemas/"), ref)
            check(ref.removeprefix("#/components/schemas/") in schemas, ref)
        for child in obj.values():
            references(child)


references(api)
details = schemas["ErrorEnvelope"]["properties"]["error"]["properties"]["details"]
check(details["type"] == "array", "Invalid error details type")
check(set(details["items"]["required"]) == {"field", "issue"}, "Error detail fields")
check(sum(len(ops) for ops in api["paths"].values()) == 60, "Unexpected HTTP operation count")
for row, mapped, item in zip(catalogue, matrix, client["item"], strict=True):
    ident = row["API ID"]
    path = row["Path"]
    method = row["Method"]
    for field in ["API ID", "Method", "Path", "Module"]:
        check(row[field] == mapped[field], f"{ident} matrix {field}")
    request = item["request"]
    check(item["name"].startswith(ident + " "), f"{ident} Postman ID")
    check(request["method"] == method, f"{ident} Postman method")
    if ident == "API-042":
        check(api["x-external-s3-upload"]["operationId"] == ident, ident)
        check(request["url"] == "{{presignedUrl}}" and request["auth"]["type"] == "noauth", ident)
        check(request["protocolProfileBehavior"]["disableCookies"], "Cookies on S3 request")
        continue
    op = api["paths"][path][method.lower()]
    check(op["operationId"] == ident, ident)
    check(bool(op.get("requestBody")) == (row["Request payload schema"] != "—"), ident)
    template = re.sub(r"\{(\w+)\}", r"{{\1}}", path)
    origin = "{{managementUrl}}" if path.startswith("/actuator/") else "{{baseUrl}}"
    check(request["url"].partition("?")[0] == origin + template, f"{ident} Postman URL")
    params = op["parameters"]
    check({p["name"] for p in params if p["in"] == "path" and p["required"]}
          == set(re.findall(r"\{(\w+)\}", path)), f"{ident} path parameters")
    headers = {h["key"] for h in request["header"]}
    for header in ("Idempotency-Key", "If-Match", "Stripe-Signature", "X-Request-ID"):
        expected = header in row["Headers"]
        check((header in headers) == expected, f"{ident} Postman header {header}")
        check(any(p["in"] == "header" and p["name"] == header for p in params) == expected,
              f"{ident} OpenAPI header {header}")
    success = row["Success response schema / HTTP status"]
    code = "200" if ident == "API-018" else success.split()[0]
    check(code in op["responses"], f"{ident} success status")
    if success.startswith("200 Page<") or ident == "API-046":
        shape = op["responses"]["200"]["content"]["application/json"]["schema"]
        check(shape["properties"]["items"].get("minItems", 0) == 0, f"{ident} empty results")
    if ident in ("API-034", "API-035"):
        check(op["security"] == [{"Session": [], "Csrf": []}], f"{ident} session security")
        check("X-XSRF-TOKEN" in headers, f"{ident} CSRF header")
    if ident == "API-025":
        check("X-Order-ETags" in op["responses"]["200"]["headers"], "Dispatch version tags")
print("Contract checks passed for 61 catalogue entries, 26 schema rows and all local references.")
