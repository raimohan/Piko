"""Run the bundled interface in Chromium with a simulated macOS host and no network."""

import os
from pathlib import Path
from playwright.sync_api import sync_playwright

root = Path(__file__).resolve().parents[1]
out = root / "build" / "previews"
out.mkdir(exist_ok=True, parents=True)
stub = """
window.events=[];
window.reply=(event,data={})=>window.pikoEvent({event,...data});
window.webkit={messageHandlers:{piko:{postMessage:msg=>{
 const {op,token}=msg;
 events.push(op);
 setTimeout(()=>{
 if(op==='ready')reply('boot',{version:'1.2.1',profile:{},trusted:false,hasKey:false});
 if(op==='preferences')reply('binding',{hotkey:true});
 if(op==='connect')reply('key',{saved:true});
 if(op==='check')reply('checked',{tag:window.simTag||''});
 if(op==='start'){window.take=token;reply('recording',{token})}
 if(op==='stop')reply('heard',{token,seconds:4,raw:'I’ll come tomorrow, wait, today instead.'});
 if(op==='edit')reply('edited',{token,choice:{finish_reason:'stop',message:{content:'I’ll come today.'}}});
 if(op==='finish')reply('finished',{token,inserted:false});
 if(op==='forget')reply('key',{saved:false});
 },4);
}}}};
"""
with sync_playwright() as kit:
    engine = kit.chromium.launch(executable_path=os.getenv("PIKO_TEST_CHROMIUM"))
    page = engine.new_page(viewport={"width": 1060, "height": 710})
    page.set_default_timeout(4000)
    errors = []
    page.on("pageerror", lambda error: errors.append(str(error)))
    page.route("https://**/*", lambda route: route.abort())
    page.add_init_script(stub)
    page.goto((root / "UI" / "index.html").as_uri())

    def hit(action):
        page.locator('[data-do="' + action + '"]').first.click()
        page.wait_for_timeout(75)

    def snapshot(name):
        page.mouse.move(3, 3)
        page.wait_for_timeout(500)
        page.screenshot(path=out / (name + ".png"))

    page.wait_for_selector(".record")
    snapshot("Home")
    assert "Smart" in page.locator("#page").inner_text()
    hit("access")
    assert page.evaluate("events.includes('access')")
    page.evaluate("reply('trust',{trusted:true})")
    assert "Click a text box" in page.locator("#page").inner_text()
    hit("toggle")
    page.fill('input[name="secret"]', "test-fixture")
    page.locator("button[type=submit]").click()
    page.wait_for_selector("#auth", state="detached")
    hit("toggle")
    for i in range(45):
        page.evaluate("n=>reply('level',{token:take,level:.5+.45*Math.cos(n),ms:n*100})", i)
    assert "Listening" in page.locator("#page").inner_text()
    hit("toggle")
    page.wait_for_selector("#result")
    assert page.locator("#result").input_value() == "I’ll come today."
    hit("original")
    assert "tomorrow" in page.locator("#raw").inner_text()
    hit("final")
    hit("copy")
    hit("back")
    hit("go:history")
    assert page.locator("article").count() == 1
    hit("clear")
    hit("confirm:clear")
    assert page.locator("article").count() == 0
    hit("go:book")
    hit("addWord")
    page.fill("input[name=written]", "Shriya")
    page.locator("button[type=submit]").click()
    page.wait_for_selector(".entrymain")
    assert "Shriya" in page.locator(".entrymain").first.inner_text()
    hit("go:settings")
    assert "Accessibility" in page.locator("#page").inner_text()
    page.evaluate("window.simTag='v1.2.2'")
    hit("checkUpdates")
    assert "1.2.2" in page.locator(".updateBanner").inner_text()
    hit("release")
    hit("choose:shortcut")
    hit("pick:shortcut:2")
    hit("go:themes")
    hit("pick:mode:2")
    hit("pick:color:5")
    assert page.locator("body.dark").count() == 1
    snapshot("Themes")
    hit("go:home")
    hit("choose:language")
    hit("pick:language:3")
    hit("choose:style")
    hit("pick:style:4")
    hit("toggle")
    hit("cancel")
    assert page.locator(".record").count() == 1
    for width, height in [(710, 495), (850, 565), (1400, 920)]:
        page.set_viewport_size({"width": width, "height": height})
        assert page.evaluate(
            "()=>{let p=document.querySelector('#page');return p.scrollWidth-p.clientWidth<2&&document.body.scrollWidth-innerWidth<2}"
        )
    assert page.evaluate("['edit','copy','save','release','cancel'].every(e=>events.includes(e))")
    assert not errors, errors
    print(
        "Interface check passed for 4 sizes, navigation, editing, history, dictionary, themes and update notice."
    )
    engine.close()
