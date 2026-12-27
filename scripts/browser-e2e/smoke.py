"""Check role enforcement and the fixture over the loopback gateway only."""
import json
import sys
from urllib.error import HTTPError, URLError
from urllib.request import HTTPRedirectHandler, ProxyHandler, Request, build_opener


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, *args):
        return None


client = build_opener(ProxyHandler({}), NoRedirect())


def api(path, body=None, token=None):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    request = Request("http://127.0.0.1:18080/api/v1/" + path,
                      json.dumps(body).encode() if body else None, headers)
    with client.open(request, timeout=5) as response:
        return json.load(response)


def login(role):
    return api("auth/login", {"email": role + "@example.test", "password": "BrowserOnly1!"})["accessToken"]


try:
    admin = login("admin")
    students = api("students", token=admin)
    if not any(student["name"] == "테스트학생" for student in students):
        sys.exit("Missing student fixture")
    guest = login("guest")
    try:
        api("students", token=guest)
    except HTTPError as error:
        if error.code != 403:
            raise
    else:
        sys.exit("Guest accessed the student list")
except HTTPError as error:
    if error.code not in (502, 503, 504):
        print(error, file=sys.stderr)
    sys.exit(1)
except (URLError, ConnectionError, TimeoutError):
    sys.exit(1)
print("Browser API ready. Seeded student visible to admin and forbidden to guest.")
