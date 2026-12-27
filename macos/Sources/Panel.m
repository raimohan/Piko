#import "Piko.h"

static NSColor *RGB(unsigned value) {
  return [NSColor colorWithSRGBRed:((value >> 16) & 255) / 255.0
                             green:((value >> 8) & 255) / 255.0
                              blue:(value & 255) / 255.0
                             alpha:1];
}
static void roundRect(double x, double y, double width, double height, double radius, NSColor *color) {
  [color setFill];
  [[NSBezierPath bezierPathWithRoundedRect:NSMakeRect(x, y, width, height) xRadius:radius
                                   yRadius:radius] fill];
}
static void stroke(double x, double y, double x2, double y2, NSColor *color) {
  [color setStroke];
  NSBezierPath *path = [NSBezierPath bezierPath];
  path.lineWidth = 2.6;
  path.lineCapStyle = NSLineCapStyleRound;
  [path moveToPoint:NSMakePoint(x, y)];
  [path lineToPoint:NSMakePoint(x2, y2)];
  [path stroke];
}
@interface MeterView : NSView {
  double levels[21];
  double elapsed;
  NSPoint origin, start;
  BOOL moved;
}
@property(nonatomic, weak) PikoPanel *panel;
- (void)push:(double)level elapsed:(double)seconds;
@end
@implementation MeterView
- (BOOL)acceptsFirstMouse:(NSEvent *)event {
  return YES;
}
- (BOOL)isOpaque {
  return NO;
}
- (void)push:(double)level elapsed:(double)seconds {
  for (int i = 0; i < 20; i++)
    levels[i] = levels[i + 1];
  levels[20] = level;
  elapsed = seconds;
  [self setNeedsDisplay:YES];
}
- (void)mouseDown:(NSEvent *)event {
  origin = self.panel.frame.origin;
  start = [NSEvent mouseLocation];
  moved = NO;
}
- (void)mouseDragged:(NSEvent *)event {
  NSPoint pos = [NSEvent mouseLocation];
  double x = pos.x - start.x, y = pos.y - start.y;
  if (!moved && x * x + y * y < 16)
    return;
  moved = YES;
  NSScreen *screen = self.panel.screen ?: [NSScreen mainScreen];
  for (NSScreen *s in [NSScreen screens])
    if (NSPointInRect(pos, s.frame)) {
      screen = s;
      break;
    }
  NSRect bounds = screen.visibleFrame;
  NSSize size = self.panel.frame.size;
  NSPoint local = NSMakePoint(fmax(NSMinX(bounds), fmin(NSMaxX(bounds) - size.width, origin.x + x)),
                              fmax(NSMinY(bounds), fmin(NSMaxY(bounds) - size.height, origin.y + y)));
  [self.panel setFrameOrigin:local];
}
- (void)rightMouseDown:(NSEvent *)event {
  if (self.panel.phase == Idle)
    self.panel.onAction(@"hideMic");
}
- (void)mouseUp:(NSEvent *)event {
  if (moved)
    return;
  double x = event.locationInWindow.x;
  if (self.panel.phase == Idle)
    self.panel.onAction(@"toggle");
  else if (x < 56)
    self.panel.onAction(@"cancel");
  else if (self.panel.phase == Recording && x > self.bounds.size.width - 57)
    self.panel.onAction(@"toggle");
}
- (void)drawRect:(NSRect)dirty {
  NSSize size = self.bounds.size;
  double w = size.width, h = size.height, y = h / 2;
  unsigned accents[] = {0x3c4ff5, 0x7840d7, 0xc22d86, 0xcc334b, 0xb6520b, 0x117e55, 0x007a84, 0x505967};
  BOOL ready = self.panel.phase == Idle;
  NSColor *white = [NSColor whiteColor], *black = [NSColor blackColor], *wave = RGB(0xA7B4FF);
  roundRect(0, 0, w, h, y, ready ? RGB(accents[(unsigned)self.panel.accent % 8]) : black);
  if (ready) {
    int lines[] = {6, 15, 24, 13, 7};
    for (int i = 0; i < 5; i++)
      roundRect(w / 2 - 13 + i * 5.75, y - lines[i] / 2., 3.35, lines[i], 1.67, white);
    return;
  }
  stroke(19, y - 7, 33, y + 7, white);
  stroke(19, y + 7, 33, y - 7, white);
  if (self.panel.phase != Recording) {
    NSString *label = self.panel.phase == Opening ? @"Opening microphone…" : @"Finishing your text…";
    [label drawAtPoint:NSMakePoint(57, y - 9)
        withAttributes:@{
          NSFontAttributeName : [NSFont systemFontOfSize:14],
          NSForegroundColorAttributeName : white
        }];
    return;
  }
  for (int i = 0; i < 21; i++) {
    double length = 4 + 26 * levels[i];
    roundRect(54 + i * 5.85, y - length / 2, 3.45, length, 1.72, wave);
  }
  NSInteger seconds = (NSInteger)elapsed;
  NSString *clock = [NSString stringWithFormat:@"%ld:%02ld", (long)(seconds / 60), (long)(seconds % 60)];
  [clock drawAtPoint:NSMakePoint(w - 105, y - 10)
      withAttributes:@{
        NSFontAttributeName : [NSFont monospacedDigitSystemFontOfSize:16 weight:0.25],
        NSForegroundColorAttributeName : white
      }];
  roundRect(w - 51, y - 22, 44, 44, 22, white);
  stroke(w - 38, y, w - 32, y - 6, black);
  stroke(w - 32, y - 6, w - 20, y + 7, black);
}
@end

@implementation PikoPanel
- (instancetype)init {
  NSRect area = [NSScreen mainScreen].visibleFrame;
  self = [super initWithContentRect:NSMakeRect(NSMidX(area) - 26, NSMinY(area) + 26, 52, 52)
                          styleMask:NSWindowStyleMaskBorderless | NSWindowStyleMaskNonactivatingPanel
                            backing:NSBackingStoreBuffered
                              defer:NO];
  if (self) {
    self.opaque = NO;
    self.backgroundColor = [NSColor clearColor];
    self.hasShadow = YES;
    self.floatingPanel = YES;
    self.hidesOnDeactivate = NO;
    self.level = NSFloatingWindowLevel;
    self.collectionBehavior = NSWindowCollectionBehaviorCanJoinAllSpaces |
                              NSWindowCollectionBehaviorFullScreenAuxiliary |
                              NSWindowCollectionBehaviorIgnoresCycle;
    self.releasedWhenClosed = NO;
    MeterView *view = [[MeterView alloc] initWithFrame:NSMakeRect(0, 0, 52, 52)];
    view.panel = self;
    view.autoresizingMask = NSViewWidthSizable | NSViewHeightSizable;
    self.contentView = view;
  }
  return self;
}
- (BOOL)canBecomeKeyWindow {
  return NO;
}
- (BOOL)canBecomeMainWindow {
  return NO;
}
- (NSTimeInterval)animationResizeTime:(NSRect)newFrame {
  return .19;
}
- (void)showForPhase:(PikoPhase)phase floating:(BOOL)floating {
  self.phase = phase;
  if (!floating) {
    [self orderOut:nil];
    return;
  }
  double w = phase == Idle ? 52 : phase == Recording ? 294 : 238, h = phase == Idle ? 52 : 58;
  NSRect area = (self.screen ?: [NSScreen mainScreen]).visibleFrame, old = self.frame;
  double x = fmin(NSMaxX(area) - w, fmax(NSMinX(area), NSMidX(old) - w / 2));
  double y = fmin(NSMaxY(area) - h, fmax(NSMinY(area), NSMidY(old) - h / 2));
  BOOL animated = self.motion && self.visible &&
                  ![NSWorkspace sharedWorkspace].accessibilityDisplayShouldReduceMotion;
  [self setFrame:NSMakeRect(x, y, w, h) display:YES animate:animated];
  [self.contentView setNeedsDisplay:YES];
  [self invalidateShadow];
  [self orderFrontRegardless];
}
- (void)addLevel:(double)value elapsed:(double)seconds {
  [(MeterView *)self.contentView push:value elapsed:seconds];
}
@end
