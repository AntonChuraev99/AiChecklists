"""Live tests run only when asked for.

Some modules here call the DEPLOYED functions: they register users in production and can spend Gemini
tokens. They declare the endpoint as a module-level BASE, and that is what this file looks for, so a new
live module is covered without being listed anywhere.

    GISTI_LIVE_TESTS=1 python -m pytest firebase-functions/tests/test_chat_agent.py
"""

import os

import pytest

_LIVE_HOST = "cloudfunctions.net"


def pytest_collection_modifyitems(items):
    if os.environ.get("GISTI_LIVE_TESTS") == "1":
        return
    skip = pytest.mark.skip(reason="calls the deployed functions; set GISTI_LIVE_TESTS=1 to run")
    for item in items:
        if _LIVE_HOST in str(getattr(getattr(item, "module", None), "BASE", "")):
            item.add_marker(skip)
