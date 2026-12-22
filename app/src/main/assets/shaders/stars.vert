layout(location=0) in vec4 aStar;      // direction * 400, brightness
uniform mat4 uViewProj; uniform vec3 uCam; uniform float uPx; out float vS;
void main(){ vS=aStar.w; gl_Position=uViewProj*vec4(aStar.xyz+uCam,1.); gl_PointSize=(1.6+aStar.w*1.5)*uPx; }
