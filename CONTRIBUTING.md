# Contributing to Piko

Start with [Android](android/README.md) or [Windows](windows/README.md). A change to spelling, dictation behavior or version checks usually needs a matching change on both platforms.

## Before opening a pull request

1. Reproduce the behavior with a short, fictional example. For a transcription issue, include what was heard, what Piko produced and what you expected. Mention the language and writing style.
2. Add a regression check. Android request fixtures are in [NetworkCheck.java](android/checks/NetworkCheck.java). Windows uses [Checks.cs](windows/Tests/Checks.cs). Keep these tests independent of live services.
3. Run `python tools/check_project.py` and the relevant [Android tests](android/README.md#build-and-test) or [Windows tests](windows/README.md#build-and-test). State which devices and versions you tried.
4. For visual changes, include a light and dark capture with sample data. Check that narrow windows, large text and the floating controls still work.

Keep changes focused. Do not attach API keys, signing files, personal recordings or unredacted history. For a security issue, use private reporting on GitHub if available. Otherwise ask [@raimohan](https://github.com/raimohan) for a private reporting channel without posting the details publicly.
