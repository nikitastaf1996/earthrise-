// Tile of undisturbed dust: (slope x, slope y, height, albedo)
#include noise.glsl
in vec2 vUv; out vec4 o; uniform float uN;
float f(vec2 p){ float s=0.,a=.5,n=5.; for(int i=0;i<8;i++){ s+=a*pn(p*n,n,float(i)*17.); a*=.52; n*=2.; } return s; }
void main(){
  float e=1./uN, c=f(vUv);
  vec2 g=vec2(f(vUv+vec2(e,0))-f(vUv-vec2(e,0)),f(vUv+vec2(0,e))-f(vUv-vec2(0,e)))/(2.*e);
  float m=pn(vUv*4.,4.,90.)*.6+pn(vUv*11.,11.,50.)*.4, sp=pow(pn(vUv*uN*.25,uN*.25,9.),14.);
  o=vec4(g*.035,c*.035,(m-.5)*.32+sp*.5);
}
