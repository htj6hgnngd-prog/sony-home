package local.sony.home;
/** Main-thread-only coalescing for provider reads. */
final class HistoryRefreshGate {
 private boolean busy,pending;
 boolean begin(){if(busy){pending=true;return false;}busy=true;return true;}
 boolean finish(){busy=false;boolean next=pending;pending=false;return next;}
 void cancelPending(){pending=false;}
}
