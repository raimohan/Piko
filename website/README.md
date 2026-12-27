# Piko website

[Project overview](../README.md) · [HTML](index.html) · [Styles](site.css) · [Interactions](site.js)

The page is static. Its demo plays written examples without using a microphone or Groq key. The typeface, bird, sky and app previews are local assets.

## Preview

Run this from the repository root and open [localhost:8000/website/](http://localhost:8000/website/).

```sh
python3 -m http.server 8000 --bind 127.0.0.1
```

The download dialog uses the sibling [Installers](../Installers/) folder. Serve the repository root when testing those links.

## Build a standalone site

```sh
python3 tools/build_site.py
```

The output in `build/site/` contains the page, local assets, test installers and checksums. Point a static host at that directory. The source link goes to the main branch on GitHub. Rebuild after replacing installer files or changing their checksums.

## Test

Install Playwright and Chromium, then run `python3 website/check_site.py` from the repository root. It checks desktop and phone layouts, platform switching, preview images, motion preferences and download targets.
