in float vS; out vec4 o; uniform float uA;
void main(){ float d=length(gl_PointCoord-.5)*2.; o=vec4(vec3(vS*uA*smoothstep(1.,.1,d)),1.); }
