#pragma once
#import <AVFoundation/AVFoundation.h>
#import <ApplicationServices/ApplicationServices.h>
#import <Carbon/Carbon.h>
#import <Cocoa/Cocoa.h>
#import <Security/Security.h>
#import <WebKit/WebKit.h>
#import <dispatch/dispatch.h>
#include <math.h>
#include <sys/stat.h>
#include <unistd.h>

typedef NS_ENUM(NSInteger, PikoPhase) { Idle, Opening, Recording, Working };

@interface PikoPanel : NSPanel
@property(nonatomic, copy) void (^onAction)(NSString *);
@property(nonatomic) PikoPhase phase;
@property(nonatomic) NSInteger accent;
@property(nonatomic) BOOL motion;
- (void)showForPhase:(PikoPhase)phase floating:(BOOL)floating;
- (void)addLevel:(double)value elapsed:(double)seconds;
@end

@interface PikoTarget : NSObject
+ (instancetype)capture;
+ (void)restorePasteboard;
- (NSString *)insertText:(NSString *)text;
@end

@interface PikoApp : NSObject <NSApplicationDelegate, NSWindowDelegate, WKScriptMessageHandler,
                               WKNavigationDelegate, NSURLSessionTaskDelegate>
@property(nonatomic, strong) NSWindow *window;
@property(nonatomic, strong) WKWebView *view;
@property(nonatomic, strong) NSStatusItem *status;
@property(nonatomic, strong) NSMenuItem *toggleMenu;
@property(nonatomic, strong) PikoPanel *panel;
@property(nonatomic, strong) NSURL *indexURL;
@property(nonatomic, strong) NSURL *folder;
@property(nonatomic, strong) NSURL *audioURL;
@property(nonatomic, strong) AVAudioRecorder *recorder;
@property(nonatomic, strong) NSTimer *meter;
@property(nonatomic, strong) NSURLSession *session;
@property(nonatomic, strong) NSURLSessionDataTask *request;
@property(nonatomic, strong) NSData *clip;
@property(nonatomic, strong) NSNumber *token;
@property(nonatomic, strong) NSDictionary *preferences;
@property(nonatomic, strong) NSDictionary *input;
@property(nonatomic, strong) PikoTarget *destination;
@property(nonatomic, strong) PikoTarget *pendingDestination;
@property(nonatomic) NSTimeInterval elapsed;
@property(nonatomic) PikoPhase phase;
@property(nonatomic) NSInteger shortcut;
@property(nonatomic) EventHotKeyRef hotkey;
@property(nonatomic) BOOL ready;
@property(nonatomic) BOOL retryable;
@property(nonatomic) BOOL checking;
- (void)emit:(NSString *)event fields:(NSDictionary *)fields;
- (void)notify:(NSString *)message;
- (void)present:(id)sender;
- (void)setStage:(PikoPhase)stage;
- (void)toggle:(id)sender;
@end
@interface PikoApp (Speech)
- (void)startSpeech:(NSDictionary *)input;
- (void)stopSpeech;
- (void)discard;
- (void)retry;
- (void)edit:(NSDictionary *)message;
- (void)finish:(NSDictionary *)message;
- (void)checkUpdates;
- (void)setCredential:(NSString *)value;
- (BOOL)hasCredential;
@end
