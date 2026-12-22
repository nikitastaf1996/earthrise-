#include noise.glsl
in vec2 vP; in vec3 vV; out vec4 o;
float prof(float t){ float d=.34*vV.y, rim=.085*vV.y, k=mix(.42,.10,vV.y);
  float a=max(-d+(d+rim*1.6)*t*t, -d*.86), b=rim*1.6*pow(max(t,.35),-3.2);
  float h=clamp(.5+.5*(b-a)/k,0.,1.); return (mix(b,a,h)-k*h*(1.-h)*.35)*smoothstep(3.2,1.9,t); }
void main(){
  float t=length(vP); if(t>3.2) discard; vec2 d=vP/max(t,1e-4);
  float w=1.+(.16*vn(d*1.7+vV.z)-.08); t*=w;
  float s=(prof(t+.03)-prof(t-.03))/.06;
  float ray=.45+.9*vn(d*4.+vV.z);
  float al= vV.y>.9 ? (.55*smoothstep(1.25,.5,t)+.42*ray*exp(-max(t-.8,0.)*1.7)*smoothstep(3.2,1.8,t)) : -.05*smoothstep(1.1,.2,t);
  o=vec4(d*s, prof(t)*vV.x, al);
}
