#!/usr/bin/env python3
"""Non-mutating OpenAPI regression against a local development instance only."""
import json
import os
from urllib.parse import urlparse
from urllib.request import Request, urlopen
from urllib.error import HTTPError

base = os.environ.get("RELEASE_BASE","http://127.0.0.1:8080").rstrip("/")
assert urlparse(base).hostname in {"localhost","127.0.0.1","::1"}
methods = {"get","post","put","delete","patch","head","options","trace"}

def call(path,expected=200):
    try:
        with urlopen(Request(base+path),timeout=30) as response:
            status,raw=response.status,response.read()
    except HTTPError as response:
        status,raw=response.code,response.read()
    assert status==expected,(path,status,expected)
    print(f"PASS {path} ({status})",flush=True)
    return raw

def document(path):
    doc=json.loads(call(path))
    assert doc["openapi"].startswith("3.")
    assert doc["components"]["securitySchemes"]["bearerAuth"]["scheme"]=="bearer"
    assert doc["servers"][0]["url"]=="/"
    assert "PlatformApiError" in doc["components"]["schemas"]
    return doc

def operations(doc):
    return {(path,method) for path,entry in doc["paths"].items() for method in entry if method in methods}

root=document("/v3/api-docs")
assert all(p.startswith("/api/v1/") for p in root["paths"])
assert len(operations(root))>50
assert root["paths"]["/api/v1/auth/login"]["post"].get("security",[])==[]
assert root["paths"]["/api/v1/businesses/{id}"]["get"].get("security",[])==[]
assert root["paths"]["/api/v1/businesses/mine"]["get"]["security"]==[{"bearerAuth":[]}]
assert root["paths"]["/api/v1/users/me"]["get"]["security"]==[{"bearerAuth":[]}]
assert root["paths"]["/api/v1/admin/payments"]["get"]["x-required-roles"]==["ADMIN","SUPER_ADMIN"]
logout=root["paths"]["/api/v1/auth/logout"]["post"]
assert not any(p.get("name","").lower()=="authorization" for p in logout.get("parameters",[]))
assert all("429" in root["paths"][p][m]["responses"] for p,m in operations(root))
assert b"openapi:" in call("/v3/api-docs.yaml")
assert b"Swagger UI" in call("/swagger-ui.html")
config=json.loads(call("/v3/api-docs/swagger-config"))
groups=["01-account","02-directory","03-commerce","04-services","05-jobs","06-growth","07-support","08-admin"]
assert {x["url"].split("/")[-1] for x in config["urls"]}==set(groups)
assert config.get("persistAuthorization",False) is False
union=set()
for group in groups:
    doc=document("/v3/api-docs/"+group)
    actions=operations(doc)
    assert actions and not union.intersection(actions),group
    assert all(p.startswith("/api/v1/admin/")==(group=="08-admin") for p,m in actions),group
    for p,m in actions:
        assert doc["paths"][p][m].get("security",[])==root["paths"][p][m].get("security",[]),(group,p,m)
    union.update(actions)
assert union==operations(root),(operations(root)-union,union-operations(root))
call("/api/v1/users/me",401)
call("/api/v1/admin/payments",401)
print(f"PASS: {len(union)} operations in {len(groups)} non-overlapping Swagger groups; public/private access preserved")
