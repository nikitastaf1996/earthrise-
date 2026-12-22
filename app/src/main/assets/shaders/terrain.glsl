#include noise.glsl
// Half a world: ground exists where z > edge(x). The rest is cliff, and then nothing.
uniform sampler2D tReg,tRock; uniform vec2 uOff; uniform vec3 uCam,uSun; uniform float uK,uH;
const mat2 M1=mat2(.7986,.6018,-.6018,.7986), M2=mat2(.3256,.9455,-.9455,.3256);
#define PA 5.3
#define PB 1.57
#define PC .43
float edge(float x){ float s=(vn(vec2(x*.33,3.1))-.5)*1.5+(vn(vec2(x*1.1,9.7))-.5)*.62;
  float b=vn(vec2(x*2.7,1.3)); s+=(abs(b-.5)-.25)*.40; s+=(vn(vec2(x*8.,5.))-.5)*.10+(vn(vec2(x*23.,2.))-.5)*.035; return s; }
float hills(vec2 p){ float h=(vn(p*.62+vec2(4.3,1.7))-.5)*.085+(vn(p*1.45+7.9)-.5)*.045+(vn(p*3.4+2.2)-.5)*.016;
  vec2 q=p-uOff-vec2(-.95,15.55); h+=.05*exp(-dot(q*vec2(1.7,.8),q*vec2(1.7,.8))*2.2); return h-.012; }
float groundY(vec2 p,float lod){ vec2 g=p+uOff; float e=p.y-edge(p.x);
  float h=hills(g)+textureLod(tReg,g/PA,2.+lod).z*PA+textureLod(tReg,M1*g/PB,3.+lod).z*PB*.7;
  h-=.055*exp(-max(e,0.)*9.); vec2 d=p-uCam.xz; return -uH+h-uK*dot(d,d); }
