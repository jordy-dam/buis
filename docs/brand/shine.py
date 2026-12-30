"""The shiny BUIS logo: the letters come from the source picture, ring, face and light are drawn here.
Use: shine.py <source.jpg> <out.png>. Needs numpy and ImageMagick. make-logo.sh runs it."""
import subprocess, sys
import numpy as np
src, out = sys.argv[1], sys.argv[2]
L = np.frombuffer(subprocess.run(['magick',src,'-colorspace','Gray','-depth','8','gray:-'],capture_output=True,check=True).stdout,'uint8').reshape(2000,2000).astype(float)
k = 2000/700
# circle in the source, measured at 700 px: x 72..628, y 71..627
cx, cy, R = 1000, 997, 797
x0, y0 = int(cx-R-8), int(cy-R-8); n = int(2*R+16)
L = L[y0:y0+n, x0:x0+n]; c = cx-x0; cyy = cy-y0
Y, X = np.mgrid[0:n, 0:n].astype(float)
dx, dy = (X-c)/R, (Y-cyy)/R; r = np.hypot(dx, dy); ang = np.degrees(np.arctan2(dy, dx))
bg = 41.
def box(a,b,d,e): return (X>=(a*k-x0))&(X<=(d*k-x0))&(Y>=(b*k-y0))&(Y<=(e*k-y0))
aa = lambda d: np.clip(0.5 - d*R, 0, 1)          # anti-aliased edge from a signed distance
core = r < .84
letters = np.clip((L-62)/(228-62),0,1)*core*box(150,276.5,555,416)
extra = np.clip((L-62)/(168-62),0,1)*core*(box(400,225,460,276.5)|box(418,425,540,470))
mix = lambda a,b,t: a+(b-a)*t[...,None]
col = lambda h: np.array([int(h[i:i+2],16) for i in (0,2,4)],float)
def ramp(t, stops):
    p=[s[0] for s in stops]; return np.stack([np.interp(t,p,[col(s[1])[i] for s in stops]) for i in range(3)],-1)
def bump(a0,w): d=(ang-a0+180)%360-180; return np.exp(-(d/w)**2)
# face: deep blue-black, lit from below in our blue
face = ramp(np.clip((dy+1)/2,0,1), [(0,'1B212C'),(.45,'0D1118'),(1,'0A1322')])
glow = np.exp(-(((dx)/.62)**2+((dy-.98)/.42)**2))
face = mix(face, np.broadcast_to(col('2F86F6'),face.shape), np.clip(glow*.62,0,1))
face = mix(face, np.broadcast_to(col('5FB0FF'),face.shape), np.exp(-(((dx)/.34)**2+((dy-1.0)/.16)**2))*.5)
# soft light from above
face = mix(face, np.full(face.shape,255.), .13*np.exp(-((dx/.75)**2+((dy+1.0)/.55)**2)))
# chrome ring
m = .20+1.0*bump(-138,30)+.62*bump(38,22)+.38*bump(-52,14)+.40*bump(128,18)+.22*bump(172,10)
t = np.clip((r-.925)/.075,0,1); bevel = .72+.5*np.sin(np.pi*t)**1.5-.28*(t>.86)
ring = ramp(np.clip(m*bevel,0,1), [(0,'10151E'),(.22,'39465A'),(.5,'8FA3BD'),(.78,'E3ECF7'),(1,'FFFFFF')])
img = mix(face, ring, aa(np.abs(r-.9625)-.0375))
# thin line inside it, in our blue
line = ramp(np.clip(.25+bump(-138,55)+.8*bump(70,60),0,1), [(0,'16335E'),(.5,'2F86F6'),(1,'BFE0FF')])
img = mix(img, line, aa(np.abs(r-.885)-.0050))
halo = np.exp(-((r-.885)/.022)**2)*(.25+.75*bump(80,70))*.42*(r<.925)
img = mix(img, np.broadcast_to(col('2F86F6'),img.shape), halo)
def blur(a,s):
    q=np.arange(-int(3*s),int(3*s)+1); w=np.exp(-(q/s)**2/2); w/=w.sum()
    f=lambda v: np.convolve(v,w,'same')
    return np.apply_along_axis(f,1,np.apply_along_axis(f,0,a))
words = np.clip(letters+extra,0,1)
img = mix(img, np.broadcast_to(col('2F86F6'),img.shape), blur(words,38)*.55)
img = mix(img, np.zeros(img.shape), np.roll(np.roll(blur(words,9),12,0),7,1)*.75)
# chrome letters: sky, a horizon, light coming back from the ground
ty = np.clip((Y-(276.5*k-y0))/((412-276.5)*k),0,1)
face_l = ramp(ty, [(0,'FFFFFF'),(.30,'EAF2FC'),(.50,'B4C8E2'),(.535,'7D97BA'),(.60,'A9C0DE'),(.82,'F2F8FF'),(1,'FFFFFF')])
sheen = np.exp(-(((X-c)+(Y-cyy)*.55+R*.30)/(R*.055))**2)*.75
face_l = mix(face_l, np.full(face_l.shape,255.), sheen)
img = mix(img, face_l, letters)
edge = np.clip(letters-np.roll(np.roll(letters,4,0),4,1),0,1)      # lit upper-left edge
img = mix(img, np.full(img.shape,255.), edge*.9)
edge = np.clip(letters-np.roll(np.roll(letters,-4,0),-4,1),0,1)    # blue lower-right edge
img = mix(img, np.broadcast_to(col('3C78C8'),img.shape), edge*.75)
ex = np.where(box(400,225,460,276.5)[...,None], ramp(np.clip((Y-(228*k-y0))/(48*k),0,1),[(0,'FFFFFF'),(1,'9DB4D2')]), np.broadcast_to(col('6DB5FF'),img.shape))
img = mix(img, ex, extra)
# one glint where the light hits the ring
a=np.radians(-138); gx,gy=dx-.9625*np.cos(a),dy-.9625*np.sin(a); d=np.hypot(gx,gy)
u,v=(gx+gy)/2**.5,(gx-gy)/2**.5
glint=np.exp(-(d/.035)**2)+.9*np.exp(-np.abs(gx)/.055-(gy/.0045)**2)+.9*np.exp(-np.abs(gy)/.055-(gx/.0045)**2)
img = mix(img, np.full(img.shape,255.), np.clip(glint,0,1))
alpha = np.maximum(aa(r-1.0), np.clip(glint,0,1)*(r>1.0))
raw = np.dstack([np.clip(img,0,255),alpha*255]).round().astype('uint8')
subprocess.run(['magick','-size',f'{n}x{n}','-depth','8','rgba:-','-filter','Lanczos','-resize','1024x1024','PNG32:'+out],input=raw.tobytes(),check=True)
