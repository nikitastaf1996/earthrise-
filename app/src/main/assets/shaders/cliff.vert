#include terrain.glsl
#include cells.glsl
// The broken face: a sheet that follows the fracture line and hangs down from it into the dark.
layout(location=0) in vec2 aPos;
uniform mat4 uViewProj;
out vec3 vP,vN; out vec2 vG,vW; out float vD;
float relief(vec2 w){ // how far the face stands out at (along, down)
  vec2 q=w+.18*vec2(vn(w*2.1),vn(w*2.1+9.)); vec4 c=cells(q*vec2(1.15,.62)), d=cells(q*vec2(3.4,2.1)+5.);
  return (c.x-.5)*.34*smoothstep(0.,.22,c.z)+(d.x-.5)*.11*smoothstep(0.,.25,d.z)+(vn(w*.8)-.5)*.5; }
vec3 at(float x,float v){
  float e=edge(x), t=(v-.12)/.88;
  if(t<=0.){ vec2 p=vec2(x,e+.09*(-t)/.13636); return vec3(p.x,groundY(p,2.),p.y); }
  float d=11.*pow(t,2.1), k=smoothstep(0.,.35,d);
  float z=e-.03*smoothstep(0.,.03,d)-d*.16-relief(vec2(x,d))*k;
  return vec3(x,groundY(vec2(x,e),2.)-d,z); }
void main(){
  float x=uCam.x+13.*sinh(4.4*aPos.x)/sinh(4.4), v=aPos.y;
  vec3 P=at(x,v); float h=.006+.004*abs(x-uCam.x); vec3 a=at(x+h,v)-at(x-h,v), b=at(x,min(v+.006,1.))-at(x,v-.006);
  vN=normalize(cross(b,a)); vP=P; vG=P.xz+uOff; float t=max(0.,(v-.12)/.88); vD=t>0.?11.*pow(t,2.1):0.; vW=vec2(x,vD);
  gl_Position=uViewProj*vec4(P,1.);
}
