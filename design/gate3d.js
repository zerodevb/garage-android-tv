// The gate lies on the plane z=0. Same camera for the render and for the moving light.
const CAM={e:[-2.5,-4.3,5.0],t:[0,0,0],f:1350,cx:1375,cy:322};
const GEARS=[[-1.5,1.25],[-1.5,-1.25],[0,1.25],[0,-1.25],[1.5,1.25],[1.5,-1.25]];
function basis(c){const s=(a,b)=>a.map((v,i)=>v-b[i]),n=a=>{const l=Math.hypot(...a);return a.map(v=>v/l)},x=(a,b)=>[a[1]*b[2]-a[2]*b[1],a[2]*b[0]-a[0]*b[2],a[0]*b[1]-a[1]*b[0]];const w=n(s(c.t,c.e)),u=n(x(w,[0,0,1]));return{w,u,v:x(u,w)}}
function project(p){const b=basis(CAM),d=p.map((v,i)=>v-CAM.e[i]),k=a=>a[0]*d[0]+a[1]*d[1]+a[2]*d[2],z=k(b.w);return[CAM.cx+CAM.f*k(b.u)/z,CAM.cy-CAM.f*k(b.v)/z,CAM.f/z]}
