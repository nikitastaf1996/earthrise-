layout(location=0) in vec2 aPos;       // x: 0..1 longitude, y: 0..1 north to south
uniform mat4 uViewProj,uModel; uniform float uRadius;
out vec2 vUv; out vec3 vN,vP;
void main(){
  float ph=aPos.x*6.2831853, th=aPos.y*3.14159265;
  vec3 n=vec3(-cos(ph)*sin(th),cos(th),sin(ph)*sin(th));
  vUv=aPos; vN=mat3(uModel)*n; vP=vN*uRadius; gl_Position=uViewProj*vec4(vP,1.);
}
