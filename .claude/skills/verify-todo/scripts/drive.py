#!/usr/bin/env python3
"""Drive the TODO app in a real browser and write proof.

Usage: drive.py <journey>   where journey is add-list | complete-edit-delete | stale-tab-conflict | done-title-lock
Reads VERIFY_URL, VERIFY_API, VERIFY_EVIDENCE (set by env.sh). Exit 0 = every assertion held.
Each journey writes to $VERIFY_EVIDENCE/<journey>/: steps.log (action + observed state), *.png, *.aria.txt, api-*.json.
Journeys create their own todos with a unique prefix, so they can run in any order on one instance.
"""
import json, os, sys, time, urllib.request
from pathlib import Path
from playwright.sync_api import sync_playwright, expect

URL, API = os.environ["VERIFY_URL"], os.environ["VERIFY_API"]
OUT = Path(os.environ["VERIFY_EVIDENCE"]) / sys.argv[1]
OUT.mkdir(parents=True, exist_ok=True)
LOG = open(OUT / "steps.log", "w", encoding="utf-8")
RUN = time.strftime("%H%M%S")


def step(msg):
    line = f"[{time.strftime('%H:%M:%S')}] {msg}"
    print(line); LOG.write(line + "\n"); LOG.flush()


def api(method, path, body=None):
    """Read-only second view (and fixture setup). Returns (status, parsed json or None)."""
    req = urllib.request.Request(API + path, method=method, data=None if body is None else json.dumps(body).encode(),
                                 headers={"Content-Type": "application/json"})
    try:
        with urllib.request.urlopen(req) as r:
            raw = r.read(); return r.status, (json.loads(raw) if raw else None)
    except urllib.error.HTTPError as e:
        raw = e.read(); return e.code, (json.loads(raw) if raw else None)


def find(title):
    _, todos = api("GET", "/api/todos")
    return next((t for t in todos if t["title"] == title), None)


def proof(page, name):
    page.screenshot(path=str(OUT / f"{name}.png"), full_page=True)
    (OUT / f"{name}.aria.txt").write_text(page.locator("body").aria_snapshot(), encoding="utf-8")
    _, todos = api("GET", "/api/todos")
    (OUT / f"api-{name}.json").write_text(json.dumps(todos, ensure_ascii=False, indent=2), encoding="utf-8")
    step(f"proof: {name}.png, {name}.aria.txt, api-{name}.json ({len(todos)} todos)")


def add(page, title):
    step(f"type {title!r} into textbox '新しいTODOのタイトル' and click 追加")
    page.get_by_role("textbox", name="新しいTODOのタイトル").fill(title)
    page.get_by_role("button", name="追加", exact=True).click()


def row(page, title):
    return page.get_by_role("listitem").filter(has=page.locator(".title", has_text=title))


def add_list(page, ctx):
    page.goto(URL); expect(page.get_by_role("heading", name="TODO")).to_be_visible()
    t = f"牛乳を買う {RUN}"
    add(page, f"   {t}  ")
    expect(row(page, t)).to_be_visible()
    got = find(t); assert got and got["status"] == "OPEN" and got["version"] == 0, got
    step(f"API shows {got}")
    assert page.locator(".title", has_text=t).first.inner_text() == t, "title must be stored trimmed"
    proof(page, "added")
    step("type 101 chars: 追加 must be disabled and a field error shown")
    page.get_by_role("textbox", name="新しいTODOのタイトル").fill("あ" * 101)
    expect(page.get_by_role("button", name="追加", exact=True)).to_be_disabled()
    expect(page.locator(".field-error")).to_be_visible()
    status, body = api("POST", "/api/todos", {"title": "   "})
    assert status == 400 and body["code"] == "TODO_TITLE_INVALID", (status, body)
    step(f"API blank title -> {status} {body['code']}")
    proof(page, "invalid-title")


def complete_edit_delete(page, ctx):
    page.goto(URL)
    t = f"ced {RUN}"; add(page, t); expect(row(page, t)).to_be_visible()
    step("check the box named 「…」を完了にする")
    page.get_by_role("checkbox", name=f"「{t}」を完了にする").click()
    expect(page.get_by_role("checkbox", name=f"「{t}」を未完了に戻す")).to_be_checked()
    got = find(t); assert got["status"] == "DONE" and got["version"] == 1, got
    step(f"API shows {got}")
    step("filter 完了 shows it; 未完了 hides it")
    page.get_by_role("navigation", name="表示の絞り込み").get_by_role("link", name="完了", exact=True).click()
    expect(row(page, t)).to_be_visible(); assert "filter=done" in page.url, page.url
    page.get_by_role("navigation", name="表示の絞り込み").get_by_role("link", name="未完了", exact=True).click()
    expect(row(page, t)).to_have_count(0)
    page.get_by_role("navigation", name="表示の絞り込み").get_by_role("link", name="すべて", exact=True).click()
    page.get_by_role("checkbox", name=f"「{t}」を未完了に戻す").click()
    expect(page.get_by_role("checkbox", name=f"「{t}」を完了にする")).not_to_be_checked()
    step("edit: 編集 -> textbox 'タイトルを編集' -> 保存")
    row(page, t).get_by_role("button", name="編集").click()
    t2 = t + " (edited)"
    page.get_by_role("textbox", name="タイトルを編集").fill(t2)
    page.get_by_role("button", name="保存").click()
    expect(row(page, t2)).to_be_visible()
    got = find(t2); assert got["version"] == 3, got  # DONE=1, OPEN=2, title=3
    step(f"API shows {got}")
    proof(page, "edited")
    step("delete: 削除")
    tid = got["id"]; row(page, t2).get_by_role("button", name="削除").click()
    expect(row(page, t2)).to_have_count(0)
    assert find(t2) is None
    status, body = api("DELETE", f"/api/todos/{tid}?version=3")
    assert status == 404 and body["code"] == "TODO_NOT_FOUND", (status, body)
    step(f"API second delete -> {status} {body['code']}")
    proof(page, "deleted")


def stale_tab_conflict(page_a, ctx):
    t = f"conflict {RUN}"
    page_a.goto(URL); add(page_a, t); expect(row(page_a, t)).to_be_visible()
    page_b = ctx.new_page(); page_b.goto(URL); expect(row(page_b, t)).to_be_visible()
    step("tab A and tab B both hold the todo at version 0")
    row(page_a, t).get_by_role("button", name="編集").click()
    t2 = t + " A"
    page_a.get_by_role("textbox", name="タイトルを編集").fill(t2); page_a.get_by_role("button", name="保存").click()
    expect(row(page_a, t2)).to_be_visible(); step("tab A edited the title (server version 1)")
    step("tab B (still version 0) checks the box")
    page_b.get_by_role("checkbox", name=f"「{t}」を完了にする").click()
    alert = page_b.get_by_role("alert")
    expect(alert).to_contain_text("他の人がこのTODOを先に変更しました")
    expect(row(page_b, t2)).to_be_visible()  # list was reloaded
    got = find(t2); assert got["status"] == "OPEN" and got["version"] == 1, got
    step(f"conflict shown, nothing changed on server: {got}")
    proof(page_b, "conflict")
    step("tab B retries on the reloaded list")
    page_b.get_by_role("checkbox", name=f"「{t2}」を完了にする").click()
    expect(page_b.get_by_role("checkbox", name=f"「{t2}」を未完了に戻す")).to_be_checked()
    got = find(t2); assert got["status"] == "DONE" and got["version"] == 2 and "A" in got["title"], got
    step(f"retry accepted, tab A's title survived: {got}")
    proof(page_b, "retried")


def done_title_lock(page_a, ctx):
    """TODO-R15 on screen: a done todo's 編集 button is disabled, and an open edit form is dropped when the todo becomes done."""
    t = f"lock {RUN}"
    page_a.goto(URL); add(page_a, t); expect(row(page_a, t)).to_be_visible()
    step("tab A opens the edit form on the open todo (編集 is enabled)")
    expect(row(page_a, t).get_by_role("button", name="編集")).to_be_enabled()
    row(page_a, t).get_by_role("button", name="編集").click()
    expect(page_a.get_by_role("textbox", name="タイトルを編集")).to_be_visible()
    proof(page_a, "form-open")
    page_b = ctx.new_page(); page_b.goto(URL); expect(row(page_b, t)).to_be_visible()
    step("tab B completes the todo")
    page_b.get_by_role("checkbox", name=f"「{t}」を完了にする").click()
    expect(page_b.get_by_role("checkbox", name=f"「{t}」を未完了に戻す")).to_be_checked()
    got = find(t); assert got["status"] == "DONE" and got["version"] == 1, got
    step(f"API shows {got}")
    step("tab A still shows the form; adding another todo in tab A makes it reload the list")
    other = f"other {RUN}"; add(page_a, other)
    expect(row(page_a, other)).to_be_visible()
    expect(page_a.get_by_role("textbox", name="タイトルを編集")).to_have_count(0)
    step("edit form of the now-done todo was closed")
    btn = row(page_a, t).get_by_role("button", name="編集")
    expect(btn).to_be_disabled()
    assert btn.get_attribute("title") == "完了したTODOのタイトルは変えられません", btn.get_attribute("title")
    step("編集 is disabled with tooltip 完了したTODOのタイトルは変えられません")
    proof(page_a, "locked")
    status, body = api("PATCH", f"/api/todos/{got['id']}", {"version": 1, "title": "sneaky"})
    assert status == 409 and body["code"] == "TODO_ALREADY_DONE", (status, body)
    assert find(t)["version"] == 1
    step(f"API title change at current version -> {status} {body['code']}, nothing changed")
    step("un-complete in tab A: 編集 becomes enabled again")
    page_a.get_by_role("checkbox", name=f"「{t}」を未完了に戻す").click()
    expect(row(page_a, t).get_by_role("button", name="編集")).to_be_enabled()
    got = find(t); assert got["status"] == "OPEN" and got["version"] == 2, got
    step(f"API shows {got}")
    proof(page_a, "unlocked")


JOURNEYS = {"add-list": add_list, "complete-edit-delete": complete_edit_delete, "stale-tab-conflict": stale_tab_conflict,
            "done-title-lock": done_title_lock}

if __name__ == "__main__":
    with sync_playwright() as p:
        browser = p.chromium.launch()
        ctx = browser.new_context(); page = ctx.new_page()
        page.on("console", lambda m: LOG.write(f"  console.{m.type}: {m.text}\n") if m.type in ("error", "warning") else None)
        try:
            JOURNEYS[sys.argv[1]](page, ctx); step("PASS")
        except Exception as e:
            step(f"FAIL: {e!r}")
            try: proof(page, "failure")
            except Exception: pass
            sys.exit(1)
        finally:
            browser.close()
