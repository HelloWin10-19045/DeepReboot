const fs = require('fs');
const path = require('path');
const zlib = require('zlib');

function crc32(buf) {
  let crc = 0xffffffff;
  for (let i = 0; i < buf.length; i++) {
    crc ^= buf[i];
    for (let k = 0; k < 8; k++) crc = (crc & 1) ? ((crc >>> 1) ^ 0xedb88320) : (crc >>> 1);
  }
  return (crc ^ 0xffffffff) >>> 0;
}
function chunk(type, data) {
  const t = Buffer.from(type, 'ascii');
  const len = Buffer.alloc(4); len.writeUInt32BE(data.length, 0);
  const crc = Buffer.alloc(4); crc.writeUInt32BE(crc32(Buffer.concat([t, data])), 0);
  return Buffer.concat([len, t, data, crc]);
}
function encodePng(width, height, rgba) {
  const sig = Buffer.from([137,80,78,71,13,10,26,10]);
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(width,0); ihdr.writeUInt32BE(height,4);
  ihdr[8]=8; ihdr[9]=6; ihdr[10]=0; ihdr[11]=0; ihdr[12]=0;
  const raw = Buffer.alloc((width*4+1)*height);
  for (let y=0;y<height;y++) {
    const row=y*(width*4+1); raw[row]=0;
    rgba.copy(raw,row+1,y*width*4,(y+1)*width*4);
  }
  return Buffer.concat([sig,chunk('IHDR',ihdr),chunk('IDAT',zlib.deflateSync(raw,{level:9})),chunk('IEND',Buffer.alloc(0))]);
}
const clamp01=v=>v<0?0:v>1?1:v;
const smooth=(e0,e1,x)=>{const t=clamp01((x-e0)/(e1-e0));return t*t*(3-2*t);};
const mix=(a,b,t)=>a+(b-a)*t;
function pointInTri(px,py,ax,ay,bx,by,cx,cy){
  const v0x=cx-ax,v0y=cy-ay,v1x=bx-ax,v1y=by-ay,v2x=px-ax,v2y=py-ay;
  const dot00=v0x*v0x+v0y*v0y,dot01=v0x*v1x+v0y*v1y,dot02=v0x*v2x+v0y*v2y;
  const dot11=v1x*v1x+v1y*v1y,dot12=v1x*v2x+v1y*v2y;
  const inv=1/(dot00*dot11-dot01*dot01);
  const u=(dot11*dot02-dot01*dot12)*inv, v=(dot00*dot12-dot01*dot02)*inv;
  return u>=0 && v>=0 && u+v<=1;
}
function shade(x,y){
  const cx=0.5,cy=0.5,radius=0.488;
  const dx=x-cx,dy=y-cy,dist=Math.hypot(dx,dy);
  let alpha=smooth(radius,radius-0.008,dist);
  if(alpha<=0)return[0,0,0,0];
  const t=clamp01((x+y)*0.5+0.05);
  let r=mix(79,29,t),g=mix(142,78,t),b=mix(247,216,t);
  const hd=Math.hypot(x-0.32,y-0.26),hi=smooth(0.50,0.0,hd)*0.16;
  r=mix(r,255,hi);g=mix(g,255,hi);b=mix(b,255,hi);
  const rim=smooth(radius-0.028,radius-0.018,dist)*0.13;
  r=mix(r,255,rim);g=mix(g,255,rim);b=mix(b,255,rim);

  // Restart ring: 280-degree circular arrow with a gap at the top.
  const px=x-0.5,py=y-0.52;
  const pr=Math.hypot(px,py);
  const ang=Math.atan2(py,px)*180/Math.PI;
  const inGap=(ang>-130 && ang<-50);
  const ringD=Math.abs(pr-0.205);
  const ring=inGap?0:smooth(0.029,0.025,ringD);

  // Arrow head at the start of the arc (top-right), pointing clockwise.
  const theta=-50*Math.PI/180;
  const sx=0.5+0.205*Math.cos(theta), sy=0.52+0.205*Math.sin(theta);
  const tx=0.766,ty=0.643;
  const tipx=sx+0.070*tx, tipy=sy+0.070*ty;
  const bx=sx-0.020*tx, by=sy-0.020*ty;
  const nx=-0.643,ny=0.766;
  const b1x=bx-0.048*nx,b1y=by-0.048*ny;
  const b2x=bx+0.048*nx,b2y=by+0.048*ny;
  const head=pointInTri(x,y,tipx,tipy,b1x,b1y,b2x,b2y);

  const sym=Math.max(ring,head?1:0);
  r=mix(r,255,sym);g=mix(g,255,sym);b=mix(b,255,sym);
  return [r,g,b,alpha];
}
function render(size){
  const ss=4,out=Buffer.alloc(size*size*4);
  for(let y=0;y<size;y++)for(let x=0;x<size;x++){
    let ar=0,ag=0,ab=0,aa=0;
    for(let j=0;j<ss;j++)for(let i=0;i<ss;i++){
      const c=shade((x+(i+0.5)/ss)/size,(y+(j+0.5)/ss)/size);
      const a=c[3];ar+=c[0]*a;ag+=c[1]*a;ab+=c[2]*a;aa+=a;
    }
    const idx=(y*size+x)*4;
    if(aa>0){out[idx]=Math.round(ar/aa);out[idx+1]=Math.round(ag/aa);out[idx+2]=Math.round(ab/aa);out[idx+3]=Math.round(aa/(ss*ss)*255);}
  }
  return encodePng(size,size,out);
}
const dirs=[['mipmap-mdpi',48],['mipmap-hdpi',72],['mipmap-xhdpi',96],['mipmap-xxhdpi',144],['mipmap-xxxhdpi',192]];
for(const [dir,size] of dirs){
  const target=path.join(__dirname,'..','app','src','main','res',dir,'ic_launcher.png');
  fs.writeFileSync(target,render(size));
  console.log(target,size);
}
