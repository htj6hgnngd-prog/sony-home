"""Native 4K procedural floral texture, with separate day/night and blurred card textures."""
from pathlib import Path
import numpy as np
from PIL import Image,ImageFilter
W,H=3840,2160
x=np.linspace(-1.78,1.78,W,dtype=np.float32)[None,:]
y=np.linspace(-1,1,H,dtype=np.float32)[:,None]
rng=np.random.default_rng(42)
def mix(a,b,t):return a+(b-a)*t
def smooth(t):t=np.clip(t,0,1);return t*t*(3-2*t)
def gauss(t):return np.exp(-t*t)
# Coordinates with the flower centered slightly right of the screen.
X=x-.17;Y=y-.03
vign=np.clip((X*X*.12+Y*Y*.14),0,.45)
base=0.56+.12*gauss((X+.45)*.9)+.15*gauss((Y+.68)*2.8)-vign
flower=np.zeros((H,W),np.float32);mask=np.zeros((H,W),np.float32)
# Individually shaded, overlapping, ribbed organic petals. Back petals first.
for angle,length,width,offset,depth in [(-2.24,1.45,.64,.04,.62),(-1.51,1.53,.61,.05,.80),(-.70,1.48,.65,.00,.73),(.02,1.45,.61,.03,.69),(.78,1.26,.59,.02,.66),(1.60,1.32,.62,.03,.55),(2.42,1.28,.58,.04,.54),(3.10,1.27,.55,.02,.65),(-2.75,.91,.40,.02,.65),(-.38,.85,.39,.02,.80),(.85,.89,.45,.02,.63),(2.30,.84,.39,.02,.48)]:
    ca,sa=np.cos(angle),np.sin(angle)
    u=(X*ca+Y*sa-offset)/length
    w=(Y*ca-X*sa)/width
    width_at=np.power(np.maximum(0,np.sin(np.pi*np.clip(u,0,1))),.60)
    asym=.09*np.sin(9*u+angle)
    q=(w-asym)/(width_at+.0001)
    edge=1-np.abs(q)
    m=smooth(edge*100)*smooth(u*120)*smooth((1-u)*110)
    ribs=np.sin((q*58+u*5+2*np.sin(q*7+u*8)))*.5+.5
    shading=(.13+.55*smooth(u*1.7)+.25*gauss((q+.35)*2.2)-.20*np.abs(q)**2+.035*ribs)
    shading+=.12*gauss((edge-.035)*25)*smooth(u)
    shading*=depth
    flower=m*shading+(1-m)*flower;mask=m+(1-m)*mask
r=np.sqrt(X*X+Y*Y)
heart=gauss(r*7)
flower=flower*(1-.65*heart)
fine=rng.random((H,W),dtype=np.float32)-.5
out=Path("app/src/main/res/drawable-nodpi");out.mkdir(parents=True,exist_ok=True)
for name,back,low,hi in [
 ("day",(146,137,156),(38,16,54),(205,133,227)),
 ("night",(27,18,23),(15,5,10),(119,49,66))]:
    rgb=[]
    for j in range(3):
        bg=back[j]*(.53+base*.72)
        p=mix(low[j],hi[j],np.clip(flower*1.45,0,1))
        rgb.append(mix(bg,p,mask*.98)+fine*(1.9 if name=="day" else 1.0))
    im=Image.fromarray(np.clip(np.stack(rgb,-1),0,255).astype(np.uint8),"RGB")
    im.save(out/f"flower_{name}.webp","WEBP",lossless=True,method=3)
    im.resize((960,540),Image.Resampling.LANCZOS).filter(ImageFilter.GaussianBlur(12)).save(out/f"glass_{name}.webp","WEBP",lossless=True,method=3)
    assert Image.open(out/f"flower_{name}.webp").size==(W,H)
print("Day/night 4K textures and blurred glass verified")
