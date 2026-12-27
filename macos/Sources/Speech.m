#import "Piko.h"

static NSDictionary *keyQuery(void) {
  return @{
    (__bridge id)kSecClass : (__bridge id)kSecClassGenericPassword,
    (__bridge id)kSecAttrService : @"in.piko.mac.groq",
    (__bridge id)kSecAttrAccount : @"Groq API key"
  };
}
static NSString *credential(void) {
  NSMutableDictionary *q = [keyQuery() mutableCopy];
  q[(__bridge id)kSecReturnData] = @YES;
  CFTypeRef item = NULL;
  if (SecItemCopyMatching((__bridge CFDictionaryRef)q, &item) != errSecSuccess)
    return nil;
  return [[NSString alloc] initWithData:CFBridgingRelease(item) encoding:NSUTF8StringEncoding];
}
static NSString *serverError(NSInteger code) {
  if (code == 401 || code == 403)
    return @"Check your Groq key and model access in Settings.";
  if (code == 429)
    return @"Groq’s usage limit was reached. Please retry later.";
  if (code == 413)
    return @"The recording is too large. Try a shorter one.";
  if (code == 0)
    return @"Couldn’t reach Groq. Check your internet connection.";
  return @"Groq could not process this recording. Try again.";
}
static NSData *utf8(NSString *value) { return [value dataUsingEncoding:NSUTF8StringEncoding]; }
static void addPart(NSMutableData *body, NSString *boundary, NSString *name, NSString *value) {
  [body
      appendData:utf8([NSString stringWithFormat:
                                    @"--%@\r\nContent-Disposition: form-data; name=\"%@\"\r\n\r\n%@\r\n",
                                    boundary, name, value])];
}
@implementation PikoApp (Speech)
- (BOOL)hasCredential {
  NSMutableDictionary *q = [keyQuery() mutableCopy];
  q[(__bridge id)kSecReturnAttributes] = @YES;
  CFTypeRef result = NULL;
  OSStatus status = SecItemCopyMatching((__bridge CFDictionaryRef)q, &result);
  if (result)
    CFRelease(result);
  return status == errSecSuccess;
}
- (void)setCredential:(NSString *)value {
  if (self.phase != Idle) {
    [self notify:@"Finish or cancel dictation first."];
    return;
  }
  OSStatus status;
  if (!value) {
    status = SecItemDelete((__bridge CFDictionaryRef)keyQuery());
    if (status == errSecItemNotFound)
      status = errSecSuccess;
  } else {
    if (![[NSPredicate predicateWithFormat:@"SELF MATCHES %@", @"gsk_[A-Za-z0-9_-]{16,236}"]
            evaluateWithObject:value]) {
      [self notify:@"Enter a complete Groq API key."];
      return;
    }
    NSDictionary *data = @{(__bridge id)kSecValueData : utf8(value)};
    status = SecItemUpdate((__bridge CFDictionaryRef)keyQuery(), (__bridge CFDictionaryRef)data);
    if (status == errSecItemNotFound) {
      NSMutableDictionary *q = [keyQuery() mutableCopy];
      [q addEntriesFromDictionary:data];
      status = SecItemAdd((__bridge CFDictionaryRef)q, NULL);
    }
  }
  if (status != errSecSuccess) {
    [self notify:@"Couldn’t update macOS Keychain. Check Keychain access."];
    return;
  }
  [self emit:@"key" fields:@{@"saved" : @(value != nil)}];
}
- (void)eraseRecording {
  [self.meter invalidate];
  self.meter = nil;
  [self.recorder stop];
  self.recorder = nil;
  if (self.audioURL)
    [[NSFileManager defaultManager] removeItemAtURL:self.audioURL error:NULL];
  self.audioURL = nil;
}
- (void)discard {
  self.token = nil;
  [self.request cancel];
  self.request = nil;
  [self eraseRecording];
  self.input = nil;
  self.clip = nil;
  self.retryable = NO;
  self.destination = nil;
  self.pendingDestination = nil;
  [self setStage:Idle];
}
- (void)failure:(NSString *)why retry:(BOOL)retry {
  NSNumber *token = self.token;
  if (!token)
    return;
  BOOL again = retry && self.clip.length > 0;
  if (again) {
    self.destination = nil;
    self.pendingDestination = nil;
    self.retryable = YES;
    [self setStage:Idle];
    dispatch_after(dispatch_time(DISPATCH_TIME_NOW, 60 * NSEC_PER_SEC), dispatch_get_main_queue(), ^{
      if ([token isEqual:self.token] && self.retryable) {
        [self discard];
        [self emit:@"expired" fields:@{@"token" : token}];
      }
    });
  } else
    [self discard];
  [self emit:@"error" fields:@{@"token" : token, @"message" : why, @"retry" : @(again)}];
}
- (void)level:(NSTimer *)timer {
  if (self.phase != Recording)
    return;
  AVAudioRecorder *audio = self.recorder;
  self.elapsed = fmax(self.elapsed, audio.currentTime);
  if (!audio.isRecording || self.elapsed >= 180) {
    [self stopSpeech];
    return;
  }
  [audio updateMeters];
  double amplitude = fmin(1., fmax(.03, pow(10., [audio averagePowerForChannel:0] / 40.)));
  [self.panel addLevel:amplitude elapsed:self.elapsed];
  [self emit:@"level"
      fields:@{
        @"token" : self.token,
        @"level" : @(amplitude),
        @"ms" : @((NSInteger)(self.elapsed * 1000))
      }];
}
- (void)beginAudio {
  NSString *file = [NSString stringWithFormat:@"recording-%@.m4a", [NSUUID UUID].UUIDString];
  self.audioURL = [self.folder URLByAppendingPathComponent:file];
  NSDictionary *options = @{
    AVFormatIDKey : @(kAudioFormatMPEG4AAC),
    AVSampleRateKey : @44100,
    AVNumberOfChannelsKey : @1,
    AVEncoderBitRateKey : @64000
  };
  self.recorder = [[AVAudioRecorder alloc] initWithURL:self.audioURL settings:options error:NULL];
  self.recorder.meteringEnabled = YES;
  self.elapsed = 0;
  if (![self.recorder prepareToRecord] || ![self.recorder recordForDuration:181]) {
    [self failure:@"Cannot start recording. Check the input in System Settings → Sound." retry:NO];
    return;
  }
  [self setStage:Recording];
  [self emit:@"recording" fields:@{@"token" : self.token}];
  for (int i = 0; i < 21; i++)
    [self.panel addLevel:0 elapsed:0];
  self.meter = [NSTimer timerWithTimeInterval:1.0 / 30
                                       target:self
                                     selector:@selector(level:)
                                     userInfo:nil
                                      repeats:YES];
  [[NSRunLoop mainRunLoop] addTimer:self.meter forMode:NSRunLoopCommonModes];
}
- (void)startSpeech:(NSDictionary *)input {
  PikoTarget *candidate = self.pendingDestination;
  [self discard];
  self.input = input;
  self.token = input[@"token"];
  NSNumber *token = self.token;
  if ([input[@"external"] boolValue] && [input[@"paste"] boolValue]) {
    self.destination = candidate;
  }
  [self setStage:Opening];
  [AVCaptureDevice
      requestAccessForMediaType:AVMediaTypeAudio
              completionHandler:^(BOOL granted) {
                dispatch_async(dispatch_get_main_queue(), ^{
                  if (![self.token isEqual:token])
                    return;
                  if (granted)
                    [self beginAudio];
                  else
                    [self failure:@"Allow Piko under System Settings → Privacy & Security → Microphone."
                            retry:NO];
                });
              }];
}
- (void)URLSession:(NSURLSession *)session
                          task:(NSURLSessionTask *)task
    willPerformHTTPRedirection:(NSHTTPURLResponse *)response
                    newRequest:(NSURLRequest *)request
             completionHandler:(void (^)(NSURLRequest *))completion {
  completion(nil);
}
- (void)post:(NSString *)path
     content:(NSData *)body
        type:(NSString *)type
       reply:(void (^)(NSDictionary *, NSInteger))reply {
  NSString *key = credential();
  if (!key.length) {
    reply(nil, 401);
    return;
  }
  NSURL *url = [NSURL URLWithString:[@"https://api.groq.com/openai/v1/" stringByAppendingString:path]];
  NSMutableURLRequest *request = [NSMutableURLRequest requestWithURL:url];
  request.HTTPMethod = @"POST";
  request.HTTPBody = body;
  [request setValue:type forHTTPHeaderField:@"Content-Type"];
  [request setValue:[@"Bearer " stringByAppendingString:key] forHTTPHeaderField:@"Authorization"];
  NSNumber *token = self.token;
  self.request =
      [self.session dataTaskWithRequest:request
                      completionHandler:^(NSData *data, NSURLResponse *response, NSError *error) {
                        if (![self.token isEqual:token])
                          return;
                        self.request = nil;
                        NSInteger code = error ? 0 : ((NSHTTPURLResponse *)response).statusCode;
                        id obj = (code == 200 && data.length && data.length <= 2000000)
                                     ? [NSJSONSerialization JSONObjectWithData:data options:0 error:NULL]
                                     : nil;
                        reply([obj isKindOfClass:[NSDictionary class]] ? obj : nil, code);
                      }];
  [self.request resume];
}
- (void)upload {
  self.retryable = NO;
  [self setStage:Working];
  [self emit:@"transcribing" fields:@{@"token" : self.token}];
  NSMutableData *body = [NSMutableData data];
  NSString *boundary = [NSUUID UUID].UUIDString;
  addPart(body, boundary, @"model", @"whisper-large-v3-turbo");
  addPart(body, boundary, @"temperature", @"0");
  addPart(body, boundary, @"response_format", @"verbose_json");
  NSInteger language = [self.input[@"language"] integerValue];
  if (language)
    addPart(body, boundary, @"language", language == 1 ? @"en" : @"hi");
  NSString *prompt = self.input[@"prompt"];
  if (prompt.length)
    addPart(body, boundary, @"prompt", prompt);
  [body appendData:utf8([NSString
                       stringWithFormat:@"--%@\r\nContent-Disposition: form-data; name=\"file\"; "
                                        @"filename=\"voice.m4a\"\r\nContent-Type: audio/mp4\r\n\r\n",
                                        boundary])];
  [body appendData:self.clip];
  [body appendData:utf8([NSString stringWithFormat:@"\r\n--%@--\r\n", boundary])];
  [self post:@"audio/transcriptions"
      content:body
         type:[@"multipart/form-data; boundary=" stringByAppendingString:boundary]
        reply:^(NSDictionary *obj, NSInteger code) {
          if (!obj) {
            [self failure:serverError(code) retry:code == 0 || code == 429 || code >= 500];
            return;
          }
          self.clip = nil;
          NSString *raw =
              [obj[@"text"] isKindOfClass:[NSString class]]
                  ? [obj[@"text"] stringByTrimmingCharactersInSet:[NSCharacterSet
                                                                      whitespaceAndNewlineCharacterSet]]
                  : @"";
          NSArray *segments = [obj[@"segments"] isKindOfClass:[NSArray class]] ? obj[@"segments"] : nil;
          BOOL silence = segments.count > 0;
          for (NSDictionary *segment in segments) {
            if (![segment isKindOfClass:[NSDictionary class]] ||
                ![segment[@"no_speech_prob"] isKindOfClass:[NSNumber class]] ||
                [segment[@"no_speech_prob"] doubleValue] < .85 ||
                ([segment[@"avg_logprob"] isKindOfClass:[NSNumber class]] &&
                 [segment[@"avg_logprob"] doubleValue] > -.4)) {
              silence = NO;
              break;
            }
          }
          if (!raw.length || silence || raw.length > 40000) {
            [self failure:@"No clear speech detected. Try a shorter, clearer recording." retry:NO];
            return;
          }
          [self emit:@"heard"
              fields:@{
                @"token" : self.token,
                @"raw" : raw,
                @"seconds" : @((NSInteger)ceil(self.elapsed))
              }];
        }];
}
- (void)stopSpeech {
  if (self.phase != Recording)
    return;
  self.elapsed = fmax(self.elapsed, self.recorder.currentTime);
  [self.recorder stop];
  self.clip = [NSData dataWithContentsOfURL:self.audioURL];
  [self eraseRecording];
  if (self.elapsed < .35 || self.clip.length < 500) {
    [self failure:@"Try speaking for a little longer." retry:NO];
    return;
  }
  [self upload];
}
- (void)retry {
  if (self.retryable && self.clip.length)
    [self upload];
}
- (void)edit:(NSDictionary *)message {
  NSArray *messages = message[@"messages"];
  if (![messages isKindOfClass:[NSArray class]] || !messages.count || self.request)
    return;
  BOOL fallback = [message[@"fallback"] boolValue];
  NSDictionary *body = @{
    @"model" : fallback ? @"openai/gpt-oss-20b" : @"openai/gpt-oss-120b",
    @"messages" : messages,
    @"temperature" : @0.15,
    @"reasoning_effort" : [message[@"careful"] boolValue] ? @"medium" : @"low",
    @"include_reasoning" : @NO,
    @"max_completion_tokens" : @4096
  };
  NSData *data = [NSJSONSerialization dataWithJSONObject:body options:0 error:NULL];
  [self post:@"chat/completions"
      content:data
         type:@"application/json"
        reply:^(NSDictionary *obj, NSInteger code) {
          NSArray *choices = [obj[@"choices"] isKindOfClass:[NSArray class]] ? obj[@"choices"] : nil;
          id first = choices.firstObject;
          [self emit:@"edited"
              fields:@{
                @"token" : self.token,
                @"status" : @(code),
                @"choice" : [first isKindOfClass:[NSDictionary class]] ? first : @{}
              }];
        }];
}
- (void)finish:(NSDictionary *)message {
  NSNumber *token = self.token;
  NSString *reason = @"";
  BOOL inserted = NO;
  if ([message[@"insert"] boolValue] && [self.preferences[@"paste"] boolValue] &&
      [self.input[@"paste"] boolValue]) {
    NSString *text = message[@"value"];
    if (self.destination && [text isKindOfClass:NSString.class] && text.length && text.length <= 40000) {
      reason = [self.destination insertText:text];
      inserted = !reason.length;
    } else
      reason = @"field";
  }
  [self discard];
  [self emit:@"finished"
      fields:@{
        @"token" : token,
        @"inserted" : @(inserted),
        @"reason" : reason ?: @"",
        @"trusted" : @(AXIsProcessTrusted())
      }];
}
- (void)checkUpdates {
  if (self.checking)
    return;
  self.checking = YES;
  NSMutableURLRequest *req = [NSMutableURLRequest
      requestWithURL:[NSURL
                         URLWithString:@"https://api.github.com/repos/raimohan/Piko/releases/latest"]];
  req.timeoutInterval = 10;
  [req setValue:@"application/vnd.github+json" forHTTPHeaderField:@"Accept"];
  [req setValue:@"Piko-Mac" forHTTPHeaderField:@"User-Agent"];
  [[self.session dataTaskWithRequest:req
                   completionHandler:^(NSData *data, NSURLResponse *response, NSError *error) {
                     self.checking = NO;
                     NSInteger code = error ? 0 : ((NSHTTPURLResponse *)response).statusCode;
                     NSString *tag = code == 404 ? @"" : nil;
                     if (code == 200 && data.length && data.length <= 1048576) {
                       id json = [NSJSONSerialization JSONObjectWithData:data options:0 error:NULL];
                       if ([json isKindOfClass:[NSDictionary class]] &&
                           [json[@"tag_name"] isKindOfClass:[NSString class]] &&
                           [json[@"draft"] isKindOfClass:[NSNumber class]] &&
                           [json[@"prerelease"] isKindOfClass:[NSNumber class]]) {
                         tag = ([json[@"draft"] boolValue] || [json[@"prerelease"] boolValue])
                                   ? @""
                                   : json[@"tag_name"];
                       }
                     }
                     [self emit:@"checked" fields:tag ? @{@"tag" : tag} : @{}];
                   }] resume];
}
@end
