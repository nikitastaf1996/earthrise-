#include terrain.glsl
layout(location=0) in vec2 aPos;       // x: -1..1 across the view, y: 0..1 outwards
uniform mat4 uViewProj; uniform float uYaw,uSpread,uNear;
out vec3 vP; out vec2 vG;
void main(){
  float a=uYaw+aPos.x*uSpread, r=uNear*pow(15./uNear,aPos.y);
  vec2 p=uCam.xz+r*vec2(sin(a),cos(a));
  vP=vec3(p.x,groundY(p,log2(max(1.,r*3.))),p.y); vG=p+uOff;
  gl_Position=uViewProj*vec4(vP,1.);
}
