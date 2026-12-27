"""Exercise the static site locally. No GitHub or voice service requests are needed."""
import os
from pathlib import Path
from urllib.parse import unquote, urlparse

from playwright.sync_api import sync_playwright

root = Path(__file__).resolve().parents[1]
pages = [root / "website/index.html", root / "build/site/index.html"]
builds = {"windows":"Piko-Windows-x64.msi", "macos":"Piko-macOS-Universal.zip", "android":"Piko-Android.apk"}
with sync_playwright() as p:
    browser = p.chromium.launch(executable_path=os.getenv("PIKO_TEST_CHROMIUM"))
    for entry in pages:
        if not entry.exists() and entry == pages[1]:
            continue
        for width,height in ((360,800), (1280,850)):
            page=browser.new_page(viewport={"width":width,"height":height}, reduced_motion="reduce")
            errors=[]
            page.on("pageerror",lambda error:errors.append(str(error)))
            page.set_default_timeout(3500)
            page.goto(entry.as_uri())
            page.evaluate("document.fonts.ready")
            assert page.evaluate("document.documentElement.scrollWidth<=innerWidth+1")
            page.locator("[data-feature=mac]").click()
            page.locator(".desktop-shot").scroll_into_view_if_needed()
            page.wait_for_function("document.querySelector('.desktop-shot img').naturalWidth === 1060")
            page.locator("#motion").click()
            page.locator("#motion").click()
            for key, installer in builds.items():
                tab=page.locator(f"[data-device={key}]")
                tab.click()
                assert tab.get_attribute("aria-pressed")=="true"
                if key=="macos": assert "Accessibility" in page.locator("#record-help").inner_text()
                if key=="android":
                    assert "Piko Keyboard" in page.locator("#install-help").inner_text()
                    assert "Floating mic" in page.locator("#record-help").inner_text()
                page.locator("#device-button").click()
                selected=page.locator("#download-modal .preferred")
                assert selected.get_attribute("data-build")==key
                path=Path(unquote(urlparse(selected.evaluate("a=>a.href")).path))
                assert path.is_file() and path.name==installer
                page.locator("#download-modal .close").click()
            assert not errors, errors
            page.close()
            print(entry.relative_to(root), width, "px passed")
    browser.close()
