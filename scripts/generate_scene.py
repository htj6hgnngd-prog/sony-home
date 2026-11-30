"""Generate the actual 3840 x 2160 wallpaper offline. No external images."""
from pathlib import Path
import numpy as np
from PIL import Image
W,H=3840,2160
rng=np.random.default_rng(42)
x=np.linspace(0,1,W,dtype=np.float32)[None,:]
y=np.linspace(0,1,H,dtype=np.float32)[:,None]
def noise(w,h):
    a=rng.integers(0,256,(h,w),dtype=np.uint8)
    return (np.asarray(Image.fromarray(a).resize((W,H),Image.Resampling.BICUBIC),dtype=np.float32)-128)/128
n1=noise(64,36); n2=noise(360,202); n3=noise(1280,720)
grain=.54*n1+.31*n2+.15*n3
def smooth(a,b,z):
    t=np.clip((z-a)/(b-a),0,1)
    return t*t*(3-2*t)
def gauss(z,s):return np.exp(-np.square(z/s))
# Three sculpted planes: suspended upper stone, diagonal midplane and foreground.
upper=-.105+.60*x-.28*np.sin(np.pi*x)+.16*x*x
ridge=.16+.72*x-.30*np.sin(np.pi*x*.83)
lower=1.10-.50*x-.10*np.sin(np.pi*x)
du=y-upper; dr=y-ridge; dl=y-lower
top=1-smooth(-.004,.003,du)
mid=smooth(-.003,.004,dr)*(1-smooth(.11,.29,dr))
front=smooth(-.003,.004,dl)
# Grazing light and surface striations follow the curvature, not the screen.
striations=np.sin((du+.004*n1)*420)*.38+np.sin((dl+.003*n2)*930)*.19
stone=grain*10+striations*1.7
base=10+8*gauss(y-.45,.65)+5*gauss(x-.76,.34)
lum=base+top*(13+stone+17*gauss(du+.018,.035))
lum+=mid*(8+stone*.8+15*gauss(dr-.015,.035))
lum+=front*(15+stone*1.3+18*gauss(dl-.012,.048))
g1=gauss(du,.007)*gauss(x-.53,.32)
g2=gauss(dl,.008)*gauss(x-.83,.26)
g3=gauss(dr,.007)*gauss(x-.92,.25)
halo=gauss(du,.055)*gauss(x-.57,.25)+gauss(dl,.055)*gauss(x-.81,.24)
warm=25*halo+58*g1+56*g2+21*g3
vignette=1-.30*np.clip(((x-.5)**2+(y-.5)**2)*1.8,0,1)
rgb=np.stack([(lum+warm*1.05)*vignette,(lum+warm*.72)*vignette,(lum+warm*.49)*vignette],axis=-1)
# Very fine dithering prevents banding after quantization.
rgb+=rng.random((H,W,1),dtype=np.float32)-.5
out=Path("app/src/main/res/drawable-nodpi/scene4k.webp")
out.parent.mkdir(parents=True,exist_ok=True)
Image.fromarray(np.clip(rgb,0,255).astype(np.uint8),"RGB").save(out,"WEBP",lossless=True,method=4)
with Image.open(out) as check: assert check.size==(3840,2160)
print("Verified 3840 x 2160 lossless background:",out.stat().st_size,"bytes")
