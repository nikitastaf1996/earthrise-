// Tile of fractured rock for the cliff: (slope x, slope y, height, tone)
#include noise.glsl
in vec2 vUv; out vec4 o; uniform float uN;
float f(vec2 p){ vec2 q=p+.03*vec2(pn(p*6.,6.,3.),pn(p*6.,6.,8.)); float s=0.,a=.5,n=4.;
  for(int i=0;i<8;i++){ float r=1.-abs(2.*pn(q*n,n,float(i)*13.+2.)-1.); s+=a*r*r; a*=.55; n*=2.; } return s; }
void main(){
  float e=1./uN, c=f(vUv);
  vec2 g=vec2(f(vUv+vec2(e,0))-f(vUv-vec2(e,0)),f(vUv+vec2(0,e))-f(vUv-vec2(0,e)))/(2.*e);
  o=vec4(g*.07,c*.07,c-.5);
}
