"""Render the repository masthead from the website's local typeface and artwork."""
import os
from pathlib import Path
from playwright.sync_api import sync_playwright

brand = Path(__file__).resolve().parents[1] / "docs" / "brand"
with sync_playwright() as pw:
    browser = pw.chromium.launch(executable_path=os.getenv("PIKO_TEST_CHROMIUM"))
    page = browser.new_page(viewport={"width": 1280, "height": 414}, device_scale_factor=1.5)
    page.goto((brand / "cover.html").as_uri())
    page.evaluate("document.fonts.ready")
    assert page.evaluate("document.fonts.check('800 144px Jakarta') && document.images[0].naturalWidth > 0")
    page.screenshot(path=brand / "piko.png", omit_background=True)
    browser.close()
