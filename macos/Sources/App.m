#import "Piko.h"

static PikoApp *owner;
static OSStatus handleShortcut(EventHandlerCallRef next, EventRef event, void *context) {
  EventHotKeyID key = {0};
  if (GetEventParameter(event, kEventParamDirectObject, typeEventHotKeyID, NULL, sizeof(key), NULL,
                        &key) != noErr ||
      key.signature != 'Piko' || key.id != 1)
    return eventNotHandledErr;
  [owner toggle:nil];
  return noErr;
}

@implementation PikoApp
- (void)emit:(NSString *)event fields:(NSDictionary *)fields {
  if (!self.ready)
    return;
  NSMutableDictionary *data = [fields mutableCopy];
  data[@"event"] = event;
  NSData *json = [NSJSONSerialization dataWithJSONObject:data options:0 error:NULL];
  if (!json)
    return;
  NSString *body = [[NSString alloc] initWithData:json encoding:NSUTF8StringEncoding];
  [self.view evaluateJavaScript:[NSString stringWithFormat:@"window.pikoEvent(%@);", body]
              completionHandler:nil];
}
- (void)notify:(NSString *)message {
  [self emit:@"toast" fields:@{@"message" : message}];
}
- (void)present:(id)sender {
  [NSApp activateIgnoringOtherApps:YES];
  [self.window makeKeyAndOrderFront:nil];
  [self.window makeFirstResponder:self.view];
}
- (void)toggle:(id)sender {
  if (!self.ready) {
    [self present:nil];
    return;
  }
  pid_t pid = NSWorkspace.sharedWorkspace.frontmostApplication.processIdentifier;
  BOOL external = pid > 0 && pid != getpid();
  BOOL wantsInsertion = [self.preferences[@"paste"] boolValue];
  // Pin the field before the asynchronous WebKit callback. Never retarget an external session.
  if (self.phase == Idle) {
    self.pendingDestination =
        external && wantsInsertion && [self hasCredential] ? [PikoTarget capture] : nil;
  } else if (self.phase == Recording && external && ![self.input[@"external"] boolValue] &&
             [self.input[@"paste"] boolValue] && wantsInsertion && !self.destination) {
    // A recording started in Piko can be finished explicitly in the chosen app.
    self.destination = [PikoTarget capture];
  }
  [self emit:@"toggle" fields:@{@"external" : @(external), @"trusted" : @(AXIsProcessTrusted())}];
}
- (void)review:(id)sender {
  [self present:nil];
  [self emit:@"navigate" fields:@{@"page" : @"result"}];
}
- (void)settings:(id)sender {
  [self present:nil];
  [self emit:@"navigate" fields:@{@"page" : @"settings"}];
}
- (void)tick:(NSTimer *)timer {
  [self emit:@"tick" fields:@{}];
}
- (void)setStage:(PikoPhase)stage {
  self.phase = stage;
  self.toggleMenu.title = stage == Recording ? @"Finish Dictation" : @"Start Dictation";
  self.toggleMenu.enabled = stage == Recording || stage == Idle;
  BOOL show = [self.preferences[@"floating"] boolValue] ||
              (stage != Idle && [self.input[@"external"] boolValue]);
  [self.panel showForPhase:stage floating:show];
}
- (void)wire:(NSDictionary *)settings {
  self.preferences = settings;
  self.panel.accent = [settings[@"color"] integerValue];
  self.panel.motion = [settings[@"motion"] boolValue];
  [self setStage:self.phase];
  NSInteger value = [settings[@"shortcut"] integerValue];
  if (value < 0 || value > 3)
    value = 0;
  if (value != self.shortcut || !self.hotkey) {
    if (self.hotkey) {
      UnregisterEventHotKey(self.hotkey);
      self.hotkey = NULL;
    }
    self.shortcut = value;
    UInt32 keys[] = {kVK_Space, kVK_Space, kVK_ANSI_P, kVK_ANSI_P};
    UInt32 mods[] = {controlKey | optionKey, controlKey | shiftKey, controlKey | optionKey,
                     optionKey | shiftKey};
    EventHotKeyRef reference = NULL;
    EventHotKeyID identity = {'Piko', 1};
    if (RegisterEventHotKey(keys[value], mods[value], identity, GetApplicationEventTarget(), 0,
                            &reference) == noErr)
      self.hotkey = reference;
  }
  [self emit:@"binding" fields:@{@"hotkey" : @(self.hotkey != NULL)}];
}
- (void)add:(NSString *)title
     action:(SEL)action
        key:(NSString *)key
       menu:(NSMenu *)menu
     target:(id)target {
  NSMenuItem *item = [menu addItemWithTitle:title action:action keyEquivalent:key];
  item.target = target;
}
- (NSMenu *)submenu:(NSString *)name parent:(NSMenu *)parent {
  NSMenuItem *item = [parent addItemWithTitle:name action:NULL keyEquivalent:@""];
  item.submenu = [[NSMenu alloc] initWithTitle:name];
  return item.submenu;
}
- (void)menus {
  NSMenu *bar = [NSMenu new];
  NSMenu *app = [self submenu:@"Piko" parent:bar];
  [self add:@"About Piko" action:@selector(orderFrontStandardAboutPanel:) key:@"" menu:app target:NSApp];
  [self add:@"Settings…" action:@selector(settings:) key:@"," menu:app target:self];
  [app addItem:[NSMenuItem separatorItem]];
  [self add:@"Hide Piko" action:@selector(hide:) key:@"h" menu:app target:NSApp];
  [self add:@"Quit Piko" action:@selector(terminate:) key:@"q" menu:app target:NSApp];
  NSMenu *edit = [self submenu:@"Edit" parent:bar];
  [self add:@"Undo" action:@selector(undo:) key:@"z" menu:edit target:nil];
  [self add:@"Redo" action:@selector(redo:) key:@"Z" menu:edit target:nil];
  [edit addItem:[NSMenuItem separatorItem]];
  [self add:@"Cut" action:@selector(cut:) key:@"x" menu:edit target:nil];
  [self add:@"Copy" action:@selector(copy:) key:@"c" menu:edit target:nil];
  [self add:@"Paste" action:@selector(paste:) key:@"v" menu:edit target:nil];
  [self add:@"Select All" action:@selector(selectAll:) key:@"a" menu:edit target:nil];
  NSMenu *window = [self submenu:@"Window" parent:bar];
  [self add:@"Open Piko" action:@selector(present:) key:@"o" menu:window target:self];
  [self add:@"Minimize" action:@selector(performMiniaturize:) key:@"m" menu:window target:nil];
  [self add:@"Close" action:@selector(performClose:) key:@"w" menu:window target:nil];
  NSApp.mainMenu = bar;
  self.status = [[NSStatusBar systemStatusBar] statusItemWithLength:NSSquareStatusItemLength];
  NSString *path = [[NSBundle mainBundle] pathForResource:@"piko" ofType:@"png" inDirectory:@"UI"];
  NSImage *bird = [[NSImage alloc] initWithContentsOfFile:path];
  bird.size = NSMakeSize(22, 22);
  self.status.button.image = bird;
  self.status.button.toolTip = @"Piko";
  NSMenu *status = [[NSMenu alloc] initWithTitle:@"Piko"];
  status.autoenablesItems = NO;
  [self add:@"Open Piko" action:@selector(present:) key:@"" menu:status target:self];
  self.toggleMenu = [status addItemWithTitle:@"Start Dictation"
                                      action:@selector(toggle:)
                               keyEquivalent:@""];
  self.toggleMenu.target = self;
  [self add:@"Review Latest Text" action:@selector(review:) key:@"" menu:status target:self];
  [self add:@"Settings…" action:@selector(settings:) key:@"" menu:status target:self];
  [status addItem:[NSMenuItem separatorItem]];
  [self add:@"Quit Piko" action:@selector(terminate:) key:@"" menu:status target:NSApp];
  self.status.menu = status;
}
- (void)applicationDidFinishLaunching:(NSNotification *)note {
  NSFileManager *files = [NSFileManager defaultManager];
  NSURL *root = [files URLForDirectory:NSApplicationSupportDirectory
                              inDomain:NSUserDomainMask
                     appropriateForURL:nil
                                create:YES
                                 error:NULL];
  self.folder = [root URLByAppendingPathComponent:@"in.piko.mac" isDirectory:YES];
  [files createDirectoryAtURL:self.folder
      withIntermediateDirectories:YES
                       attributes:@{NSFilePosixPermissions : @0700}
                            error:NULL];
  for (NSString *item in [files contentsOfDirectoryAtPath:self.folder.path error:NULL]) {
    if ([item hasPrefix:@"recording-"] && [item hasSuffix:@".m4a"])
      [files removeItemAtURL:[self.folder URLByAppendingPathComponent:item] error:NULL];
  }
  NSURLSessionConfiguration *config = [NSURLSessionConfiguration ephemeralSessionConfiguration];
  config.URLCache = nil;
  config.HTTPCookieStorage = nil;
  config.URLCredentialStorage = nil;
  config.timeoutIntervalForRequest = 45;
  config.timeoutIntervalForResource = 100;
  self.session = [NSURLSession sessionWithConfiguration:config
                                               delegate:self
                                          delegateQueue:[NSOperationQueue mainQueue]];
  [self menus];
  self.panel = [PikoPanel new];
  self.shortcut = -1;
  __weak PikoApp *weak = self;
  self.panel.onAction = ^(NSString *action) {
    if ([action isEqualToString:@"toggle"])
      [weak toggle:nil];
    else
      [weak emit:action fields:@{}];
  };
  EventTypeSpec spec = {kEventClassKeyboard, kEventHotKeyPressed};
  InstallEventHandler(GetApplicationEventTarget(), handleShortcut, 1, &spec, NULL, NULL);
  self.window =
      [[NSWindow alloc] initWithContentRect:NSMakeRect(0, 0, 1040, 710)
                                  styleMask:NSWindowStyleMaskTitled | NSWindowStyleMaskClosable |
                                            NSWindowStyleMaskMiniaturizable | NSWindowStyleMaskResizable
                                    backing:NSBackingStoreBuffered
                                      defer:NO];
  self.window.title = @"Piko";
  self.window.releasedWhenClosed = NO;
  self.window.delegate = self;
  self.window.contentMinSize = NSMakeSize(710, 495);
  [self.window center];
  [self.window setFrameAutosaveName:@"PikoWorkspace"];
  WKWebViewConfiguration *webConfig = [WKWebViewConfiguration new];
  webConfig.websiteDataStore = [WKWebsiteDataStore nonPersistentDataStore];
  // Keep the global shortcut responsive after the main window is closed.
#if __MAC_OS_X_VERSION_MAX_ALLOWED >= 140000
  if ([webConfig.preferences respondsToSelector:@selector(setInactiveSchedulingPolicy:)]) {
#pragma clang diagnostic push
#pragma clang diagnostic ignored "-Wunguarded-availability-new"
    webConfig.preferences.inactiveSchedulingPolicy = WKInactiveSchedulingPolicyNone;
#pragma clang diagnostic pop
  }
#endif
  [webConfig.userContentController addScriptMessageHandler:self name:@"piko"];
  self.view = [[WKWebView alloc] initWithFrame:self.window.contentView.bounds configuration:webConfig];
  self.view.navigationDelegate = self;
  self.window.contentView = self.view;
  self.indexURL = [[NSBundle mainBundle] URLForResource:@"index"
                                          withExtension:@"html"
                                           subdirectory:@"UI"];
  [self.view loadFileURL:self.indexURL
      allowingReadAccessToURL:self.indexURL.URLByDeletingLastPathComponent];
  [self present:nil];
  [NSTimer scheduledTimerWithTimeInterval:300
                                   target:self
                                 selector:@selector(tick:)
                                 userInfo:nil
                                  repeats:YES];
}
- (void)webView:(WKWebView *)web
    decidePolicyForNavigationAction:(WKNavigationAction *)action
                    decisionHandler:(void (^)(WKNavigationActionPolicy))reply {
  NSURL *url = action.request.URL;
  BOOL local =
      action.targetFrame.isMainFrame && url.isFileURL && [url.path isEqualToString:self.indexURL.path];
  reply(local ? WKNavigationActionPolicyAllow : WKNavigationActionPolicyCancel);
}
- (void)webViewWebContentProcessDidTerminate:(WKWebView *)web {
  self.ready = NO;
  [self discard];
  [web loadFileURL:self.indexURL allowingReadAccessToURL:self.indexURL.URLByDeletingLastPathComponent];
}
- (BOOL)applicationShouldHandleReopen:(NSApplication *)app hasVisibleWindows:(BOOL)visible {
  [self present:nil];
  return YES;
}
- (void)applicationDidBecomeActive:(NSNotification *)notification {
  [self emit:@"trust" fields:@{@"trusted" : @(AXIsProcessTrusted())}];
}
- (void)applicationWillTerminate:(NSNotification *)note {
  [self discard];
  [PikoTarget restorePasteboard];
  [self.session invalidateAndCancel];
  if (self.hotkey)
    UnregisterEventHotKey(self.hotkey);
}
- (void)userContentController:(WKUserContentController *)controller
      didReceiveScriptMessage:(WKScriptMessage *)msg {
  NSURL *source = msg.frameInfo.request.URL ?: self.view.URL;
  if (msg.webView != self.view || !msg.frameInfo.isMainFrame ||
      ![msg.body isKindOfClass:[NSDictionary class]] || !source.isFileURL ||
      ![source.path isEqualToString:self.indexURL.path])
    return;
  NSDictionary *m = msg.body;
  NSString *op = m[@"op"];
  if (![op isKindOfClass:[NSString class]])
    return;
  NSURL *profile = [self.folder URLByAppendingPathComponent:@"profile.json"];
  if ([op isEqualToString:@"ready"]) {
    self.ready = YES;
    NSData *data = [NSData dataWithContentsOfURL:profile];
    id settings = data ? [NSJSONSerialization JSONObjectWithData:data options:0 error:NULL] : nil;
    NSString *version = [[NSBundle mainBundle] objectForInfoDictionaryKey:@"CFBundleShortVersionString"];
    [self emit:@"boot"
        fields:@{
          @"version" : version,
          @"hasKey" : @([self hasCredential]),
          @"trusted" : @(AXIsProcessTrusted()),
          @"profile" : [settings isKindOfClass:[NSDictionary class]] ? settings : @{}
        }];
    return;
  }
  if (!self.ready)
    return;
  NSString *value = [m[@"value"] isKindOfClass:[NSString class]] ? m[@"value"] : @"";
  if ([op isEqualToString:@"preferences"]) {
    [self wire:m[@"settings"]];
    return;
  }
  if ([op isEqualToString:@"open"]) {
    [self present:nil];
    return;
  }
  if ([op isEqualToString:@"quit"]) {
    [NSApp terminate:nil];
    return;
  }
  if ([op isEqualToString:@"save"]) {
    NSData *data = [NSJSONSerialization dataWithJSONObject:m[@"profile"] options:0 error:NULL];
    if (![data writeToURL:profile options:NSDataWritingAtomic error:NULL])
      [self notify:@"Couldn’t save changes on this Mac."];
    else
      chmod(profile.fileSystemRepresentation, 0600);
    return;
  }
  if ([op isEqualToString:@"connect"]) {
    [self setCredential:value];
    return;
  }
  if ([op isEqualToString:@"forget"]) {
    [self setCredential:nil];
    return;
  }
  if ([op isEqualToString:@"copy"]) {
    NSPasteboard *board = [NSPasteboard generalPasteboard];
    [board clearContents];
    [self notify:[board setString:value forType:NSPasteboardTypeString] ? @"Copied to clipboard."
                                                                        : @"Couldn’t copy text."];
    return;
  }
  if ([op isEqualToString:@"check"]) {
    [self checkUpdates];
    return;
  }
  if ([op isEqualToString:@"access"] && !AXIsProcessTrusted()) {
    NSDictionary *options = @{(__bridge NSString *)kAXTrustedCheckOptionPrompt : @YES};
    AXIsProcessTrustedWithOptions((__bridge CFDictionaryRef)options);
  }
  NSString *link = @{
    @"sound" : @"x-apple.systempreferences:com.apple.Sound-Settings.extension",
    @"micPrivacy" : @"x-apple.systempreferences:com.apple.preference.security?Privacy_Microphone",
    @"access" : @"x-apple.systempreferences:com.apple.preference.security?Privacy_Accessibility",
    @"keys" : @"https://console.groq.com/keys"
  }[op];
  if ([op isEqualToString:@"release"] && [m[@"tag"] isKindOfClass:[NSString class]] &&
      [[NSPredicate
          predicateWithFormat:@"SELF MATCHES %@", @"[vV]?[0-9]{1,8}\\.[0-9]{1,8}(\\.[0-9]{1,8})?"]
          evaluateWithObject:m[@"tag"]])
    link = [@"https://github.com/raimohan/Piko/releases/tag/" stringByAppendingString:m[@"tag"]];
  if (link) {
    if (![[NSWorkspace sharedWorkspace] openURL:[NSURL URLWithString:link]])
      [self notify:@"Couldn’t open the requested page."];
    return;
  }
  if (![m[@"token"] isKindOfClass:[NSNumber class]])
    return;
  if ([op isEqualToString:@"start"]) {
    if (self.phase == Idle)
      [self startSpeech:m];
    return;
  }
  if (![self.token isEqual:m[@"token"]])
    return;
  if ([op isEqualToString:@"stop"])
    [self stopSpeech];
  else if ([op isEqualToString:@"cancel"])
    [self discard];
  else if ([op isEqualToString:@"retry"])
    [self retry];
  else if ([op isEqualToString:@"edit"] && self.phase == Working)
    [self edit:m];
  else if ([op isEqualToString:@"finish"] && self.phase == Working)
    [self finish:m];
}
@end

int main(int argc, const char **argv) {
  @autoreleasepool {
    NSApplication *app = [NSApplication sharedApplication];
    owner = [PikoApp new];
    [app setActivationPolicy:NSApplicationActivationPolicyRegular];
    app.delegate = owner;
    [app run];
  }
  return 0;
}
