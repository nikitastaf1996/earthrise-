layout(location=0) in vec2 aPos;
layout(location=1) in vec4 aCrater;   // x, y, radius, freshness
out vec2 vP; out vec3 vV;
void main(){
  vP=aPos*3.2; vV=vec3(aCrater.z,aCrater.w,fract(aCrater.x*91.7+aCrater.y*37.3)*50.);
  gl_Position=vec4((aCrater.xy+vP*aCrater.z)*2.-1.,0.,1.);
}
