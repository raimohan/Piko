import os
from playwright.sync_api import sync_playwright
from pathlib import Path

root = Path(__file__).resolve().parents[1] / "UI"
out = Path(__file__).resolve().parents[1] / "artifacts" / "previews"
out.mkdir(exist_ok=True, parents=True)
mock = """
let receiver;
let data={type:'state',updates:{version:'1.2.0',tag:'',status:'Check GitHub for a newer version'},settings:{updateCheck:true,mode:0,color:0,shortcut:0,language:0,style:0,mic:-1,micName:'',paste:true,history:true,floating:false,motion:true},devices:['USB Audio'],hasKey:false,hotkey:true,launch:false,phase:'idle',words:[],recent:[],info:'',problem:'',last:null};
window.mock=data;
window.commands=[];
window.emit=arg=>receiver({data:structuredClone(arg||data)});
if(!window.chrome)window.chrome={};
window.chrome.webview={addEventListener:(type,fn)=>receiver=fn,postMessage:m=>{commands.push(m.cmd);setTimeout(()=>{
  if(m.cmd==='configure')data.settings[m.id]=m.value;
  if(m.cmd==='toggle' && !data.hasKey)return emit({type:'navigate',page:'connect'});
  if(m.cmd==='connect'){data.hasKey=true;emit();return emit({type:'connected'})}
  if(m.cmd==='toggle'){if(data.phase==='idle'){data.phase='recording'}else{
    data.phase='idle';data.last={id:'e8',text:'I’ll come today.',raw:'I’ll come tomorrow. Wait, I can come today instead.',style:0,language:0,at:new Date().toISOString(),seconds:6};data.recent=[data.last];emit();return emit({type:'navigate',page:'result'});
  }}
  if(m.cmd==='cancel')data.phase='idle';
  if(m.cmd==='word'){data.words=[{spoken:m.spoken,written:m.value}];emit();return emit({type:'wordSaved'});}
  if(m.cmd==='clear'){data.last=null;data.recent=[];}
  if(m.cmd==='copy')return emit({type:'toast',message:'Copied to clipboard.'});
  emit();
},1)}};
"""
with sync_playwright() as pl:
    b = pl.chromium.launch(headless=True, executable_path=os.getenv("PIKO_TEST_CHROMIUM"))
    page = b.new_page(viewport={"width": 1100, "height": 756})
    page.set_default_timeout(3700)
    errs = []
    page.on("pageerror", lambda e: errs.append(str(e)))
    page.on(
        "console", lambda m: print("console", m.type, m.text[:170]) if m.type == "error" else None
    )
    page.add_init_script(mock)
    page.goto((root / "index.html").as_uri())
    page.wait_for_timeout(300)
    print("errors", errs, flush=True)

    def snap(n):
        page.mouse.move(3, 3)
        page.wait_for_timeout(500 if n != "Themes" else 3150)
        page.screenshot(path=out / (n + ".png"))

    def hit(action):
        page.locator('[data-do="' + action + '"]').first.click()
        page.wait_for_timeout(70)

    def fits():
        size = page.evaluate(
            "()=>{let a=document.querySelector('#page');return [a.scrollWidth-a.clientWidth, a.scrollHeight-a.clientHeight,document.body.scrollWidth-innerWidth]}"
        )
        print("layout", page.viewport_size, size, flush=True)
        assert size[0] < 2 and size[2] < 2

    snap("Home")
    fits()
    page.evaluate(
        "emit({type:'updates',updates:{version:'1.2.0',tag:'1.2.1',status:'Update available'}})"
    )
    assert "1.2.1" in page.locator(".updateBanner").inner_text()
    snap("Update")
    hit("release")
    assert page.evaluate("commands.includes('release')")
    page.evaluate("emit({type:'updates',updates:mock.updates})")
    assert page.locator(".updateBanner").count() == 0
    hit("next")
    assert "five" in page.locator(".pair").last.inner_text()
    hit("toggle")
    snap("Connect")
    page.fill("input[name=secret]", "test-only")
    page.locator("button[type=submit]").click()
    page.wait_for_timeout(3000)
    hit("toggle")
    for i in range(46):
        page.evaluate("n=>emit({type:'level',level:.49+.39*Math.sin(n*.7),ms:n*110})", i)
    snap("Listen")
    hit("toggle")
    page.wait_for_selector("#result")
    hit("original")
    assert "tomorrow" in page.locator("#raw").inner_text()
    hit("final")
    assert "today" in page.locator("#result").input_value()
    snap("Result")
    hit("copy")
    hit("back")
    hit("go:history")
    page.fill("#search", "today")
    assert page.locator("article").count() == 1
    page.fill("#search", "abcde")
    assert page.locator("article").count() == 0
    hit("clear")
    hit("confirm:clear")
    assert page.locator("article").count() == 0
    hit("go:book")
    hit("addWord")
    page.fill("input[name=written]", "Piko")
    page.fill("input[name=spoken]", "pee ko")
    page.locator("button[type=submit]").click()
    page.wait_for_selector(".entrymain")
    assert "Piko" in page.locator(".entrymain").inner_text()
    hit("go:settings")
    snap("Settings")
    hit("checkUpdates")
    assert page.evaluate("commands.includes('checkUpdates')")
    hit("flip:updateCheck")
    assert page.evaluate("!mock.settings.updateCheck")
    hit("flip:updateCheck")
    hit("choose:mic")
    hit("pick:mic:0")
    hit("choose:shortcut")
    hit("pick:shortcut:2")
    hit("go:themes")
    hit("pick:mode:2")
    hit("pick:color:5")
    snap("Themes")
    fits()
    for i in range(8):
        hit("pick:color:" + str(i))
    hit("pick:color:1")
    hit("go:home")
    snap("Dark")
    fits()
    hit("choose:language")
    hit("pick:language:3")
    hit("choose:style")
    hit("pick:style:2")
    assert page.evaluate("mock.settings.language===3 && mock.settings.style===2")
    for width, height in [(710, 495), (850, 565), (960, 650), (1350, 840), (1560, 1000)]:
        page.set_viewport_size({"width": width, "height": height})
        fits()
        if width == 710:
            snap("Compact")
    print("UI errors", errs, flush=True)
    assert not errs
    b.close()
