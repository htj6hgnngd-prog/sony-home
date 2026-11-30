package local.sony.home;
/** Coordinates and interpolation only. Rendering is integrated separately. */
final class MotionSpec {
 static final long GLASS_PERIOD_MS=50000;
 static final long FOCUS_DURATION_MS=200;
 static double glassPhase(long elapsedMs){return Math.sin(2*Math.PI*(Math.floorMod(elapsedMs,GLASS_PERIOD_MS)/(double)GLASS_PERIOD_MS));}
 static double easing(long elapsedMs){double x=Math.max(0,Math.min(1,elapsedMs/(double)FOCUS_DURATION_MS));return x*x*(3-2*x);}
 static double focusScale(long elapsedMs){return 1+.02*easing(elapsedMs);}
}