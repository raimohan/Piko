#pragma once
#include <stdbool.h>

// Missing selection data and an invalid range are distinct. Never replace a known selection.
enum { PikoUnknownCaret = -1, PikoSelected = -2 };
typedef enum { PikoReview, PikoWrite, PikoPaste } PikoRoute;
static inline PikoRoute PikoRouteForField(bool allowed, bool sameField, long before, long now,
                                          bool canWrite, bool canPaste) {
  if (!allowed || !sameField || before < PikoUnknownCaret || now < PikoUnknownCaret || before != now)
    return PikoReview;
  if (canWrite && now >= 0)
    return PikoWrite;
  return canPaste ? PikoPaste : PikoReview;
}
static inline bool PikoStillOwnsClipboard(long ours, long current) {
  return ours >= 0 && ours == current;
}
