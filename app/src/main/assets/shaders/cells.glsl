vec2 h22(vec2 p){ return vec2(h21(p),h21(p+71.3)); }
vec4 cells(vec2 p){ vec2 i=floor(p),f=p-i; float a=9.,b=9.; vec2 id=vec2(0.); for(int y=-1;y<=1;y++)for(int x=-1;x<=1;x++){ vec2 g=vec2(x,y),q=h22(i+g); float d=length(g+q*.9-f);
  if(d<a){ b=a; a=d; id=i+g; } else if(d<b) b=d; } return vec4(h22(id),b-a,a); }
