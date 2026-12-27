// Portable tests for the same routing decisions that the macOS Accessibility host uses.
#include "../Sources/FieldPolicy.h"
#include <assert.h>
#include <stdio.h>
int main(void) {
  assert(PikoRouteForField(true,true,7,7,true,false)==PikoWrite);
  assert(PikoRouteForField(true,true,7,7,false,true)==PikoPaste);
  assert(PikoRouteForField(true,true,-1,-1,false,true)==PikoPaste);
  assert(PikoRouteForField(true,true,-1,-1,true,true)==PikoPaste);
  assert(PikoRouteForField(true,true,1,2,true,true)==PikoReview);
  assert(PikoRouteForField(true,true,-2,-2,true,true)==PikoReview);
  assert(PikoRouteForField(true,true,-1,0,true,true)==PikoReview);
  assert(PikoRouteForField(false,true,1,1,true,true)==PikoReview);
  assert(PikoRouteForField(true,false,0,0,true,true)==PikoReview);
  assert(PikoRouteForField(true,true,2,2,false,false)==PikoReview);
  assert(PikoStillOwnsClipboard(9,9));
  assert(!PikoStillOwnsClipboard(9,10));
  assert(!PikoStillOwnsClipboard(-1,-1));
  puts("13 field and clipboard policy checks passed");
}
