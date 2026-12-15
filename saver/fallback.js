// A cached winter illustration plus a small, fixed set of moving snowflakes.
// No asset fetches or readbacks, including when opened directly from disk.
function createLightSky(canvas) {
  'use strict';
  const out = canvas.getContext('2d', {alpha:false});
  const tau = 2 * Math.PI;
  let scene = null;
  const buckets = Array.from({length:5}, (_, i) => ({
    alpha: .29 + (.8 + (i + .5) * 2.6 / 5) * .16,
    flakes: []
  }));
  let seed = 41721;
  function random() {
    seed = (Math.imul(1664525,seed) + 1013904223) >>> 0;
    return seed / 4294967296;
  }

  function paint(w,h) {
    scene = document.createElement('canvas');
    scene.width = w;
    scene.height = h;
    const c = scene.getContext('2d', {alpha:false});
    // Compose in a 1000-unit-high space, with the cabin on the right third.
    const W = 1000*w/h;
    c.scale(h/1000,h/1000);
    seed = 41721;

    function circle(x,y,r,color) {
      c.fillStyle = color;
      c.beginPath(); c.arc(x,y,r,0,tau); c.fill();
    }
    function polygon(color,...xy) {
      c.fillStyle = color;
      c.beginPath(); c.moveTo(xy[0],xy[1]);
      for(let i=2;i<xy.length;i+=2) c.lineTo(xy[i],xy[i+1]);
      c.closePath(); c.fill();
    }
    function line(color,width,x,y,a,b) {
      c.strokeStyle = color; c.lineWidth = width;
      c.beginPath(); c.moveTo(x,y); c.lineTo(a,b); c.stroke();
    }
    function glow(x,y,r,color) {
      const g = c.createRadialGradient(x,y,0,x,y,r);
      g.addColorStop(0,color); g.addColorStop(1,'transparent');
      c.fillStyle = g; c.fillRect(x-r,y-r,2*r,2*r);
    }
    function gradient(y1,y2,...colors) {
      const g = c.createLinearGradient(0,y1,0,y2);
      colors.forEach((color,i) => g.addColorStop(i/(colors.length-1),color));
      return g;
    }
    function star(x,y,r,color) {
      polygon(color,x,y-r,x+r*.19,y-r*.2,x+r*.75,y,x+r*.19,y+r*.2,
              x,y+r,x-r*.19,y+r*.2,x-r*.75,y,x-r*.19,y-r*.2);
    }

    c.fillStyle = gradient(0,685,'#07152f','#123668','#5c77ac','#ffb798');
    c.fillRect(0,0,W,1000);
    // Soft, overlapping ribbons of light.
    for(let i=0;i<160;i++) {
      const t = i/160;
      c.strokeStyle = 'rgba(90,255,217,' + (.055*t*t) + ')';
      c.lineWidth = 4;
      c.beginPath(); c.moveTo(0,240-225*(1-t));
      c.bezierCurveTo(.31*W,-220+420*t,.47*W,310+85*t,W,-125+230*t);
      c.stroke();
    }
    for(let i=0;i<Math.min(900,W*.32);i++) {
      const x=random()*W,y=random()*510,r=.35+1.25*random();
      circle(x,y,r,'rgba(230,247,255,'+(.25+.65*random())+')');
      if(i%31===0) star(x,y,5.2,'#fffae3');
    }
    const mx=W*.77,my=220,mr=Math.min(60,W*.078);
    glow(mx,my,mr*4.9,'#aeecff80');
    glow(mx,my,mr*1.6,'#fff7ca99');
    circle(mx,my,mr,gradient(my-mr,my+mr,'#fffef1','#ffeac3'));
    for(let i=0;i<15;i++) {
      const a=random()*tau,d=random()*mr*.76;
      circle(mx+d*Math.cos(a),my+d*Math.sin(a),mr*(.025+.11*random()),'#dbbda120');
    }

    // Faceted snow caps recede towards the moon.
    for(let row=0;row<2;row++) {
      const base=735+row*45;
      for(let x=-80;x<W+280;) {
        const peak=345+random()*120+row*107, width=240+random()*215;
        const shade=row ? '#213f70' : '#48689b';
        const light=row ? '#5676a1' : '#91add1';
        polygon(shade,x-width,base,x,peak,x+width,base);
        polygon(light,x-width,base,x,peak,x-width*.06,peak+75,x-width*.23,peak+110,x-width*.3,peak+183);
        polygon(row?'#8dadd1':'#d4e5f0',x-width*.31,peak+(base-peak)*.31,x,peak,
                x+width*.26,peak+(base-peak)*.26,x+width*.09,peak+45,x+width*.11,peak+73,
                x-width*.02,peak+30,x-width*.15,peak+83,x-width*.13,peak+57);
        x+=width*(.47+.58*random());
      }
    }

    // Stagger the tips and shadows to keep the treeline irregular.
    function pine(x,y,height,color,snow) {
      c.save(); c.translate(x,y); c.scale(height/100,height/100);
      c.fillStyle = color; c.fillRect(-1.9,-95,3.8,95);
      for(let i=0;i<7;i++) {
        const r=5+i*2.55, top=-100+10.4*i, bottom=top+21+i*2.2;
        const skew=(random()-.5)*r*.31;
        polygon(color,skew,top,r*.65,bottom-8,r*.53,bottom-8,r,bottom,
                0,bottom-3,-r,bottom+1,-r*.63,bottom-8,-r*.76,bottom-7);
        if(snow) polygon(snow,skew,top,r*.56,bottom-8,r*.12,bottom-12,
                         -r*.27,bottom-8,-r*.18,bottom-12,-r*.81,bottom-5);
      }
      c.restore();
    }
    for(let layer=0;layer<3;layer++) {
      const level=x=>665+51*layer+33*Math.sin(x*.006+layer*2)+12*Math.sin(.017*x);
      for(let x=-24;x<W+50;) {
        const height=60+random()*(60+layer*46);
        pine(x,level(x),height,['#294c7d','#153761','#092748'][layer]);
        x+=height*(.065+random()*.17);
      }
      c.beginPath(); c.moveTo(0,1000);
      for(let x=0;x<W+20;x+=10) c.lineTo(x,level(x)-20);
      c.lineTo(W,1000); c.fillStyle=['#294c7d','#153761','#092748'][layer]; c.fill();
    }

    c.fillStyle=gradient(695,1000,'#bedbf7','#7899c7','#304b79');
    c.beginPath(); c.moveTo(0,700);
    c.bezierCurveTo(W*.28,845,W*.68,696,W,735);
    c.lineTo(W,1000); c.lineTo(0,1000); c.fill();
    const cx=W*(W<1000?.61:.725), cy=774, scale=Math.min(1.18,W/950);
    // The porch path catches the warm window light.
    c.save(); c.translate(cx,cy); c.scale(scale,scale);
    const end=246/scale;
    c.beginPath(); c.moveTo(-54,-7);
    c.bezierCurveTo(-185,61,66,73,-270,end);
    c.lineTo(5,end);
    c.bezierCurveTo(203,51,-137,55,-24,-7);
    c.fillStyle=gradient(0,end,'#ffe0ab','#b4c7d6','#7490ad'); c.fill();
    pine(-210,0,302,'#0c2440','#7d9ec3');
    pine(-169,-8,222,'#103050','#98b9db');
    pine(124,-38,239,'#102842','#7d99bb');
    glow(0,-60,230,'#ffaa4238');
    c.fillStyle='#37253a'; c.fillRect(48,-175,22,89);
    c.fillStyle='#e7f4ff'; c.fillRect(45,-181,29,10);
    c.fillStyle='#643734'; c.fillRect(-138,-89,268,89);
    for(let y=-78;y<-5;y+=11) line('#3a2131',3,-138,y,130,y);
    polygon('#402338',-140,-88,-54,-166,138,-88);
    polygon('#90a9ce',-55,-165,69,-165,151,-85,19,-85);
    polygon('#502538',-157,-89,-55,-178,32,-87,23,-78,-55,-153,-148,-77);
    polygon('#e6f3ff',-166,-91,-58,-185,73,-185,155,-90,140,-89,66,-167,
            -53,-167,-153,-81);
    line('#fff7e6',10,-56,-175,31,-87);
    line('#c3d7ef',9,26,-86,151,-86);

    function windowPane(x,y,r) {
      glow(x,y,r*3.3,'#ff8728bd');
      c.fillStyle='#352136'; c.fillRect(x-r-4,y-r-4,r*2+8,r*2+8);
      c.fillStyle=gradient(y-r,y+r,'#ffb33e','#fff2b0');
      c.fillRect(x-r,y-r,r*2,r*2);
      line('#783326',3,x-r,y,x+r,y); line('#783326',3,x,y-r,x,y+r);
      line('#e8f5ff',5,x-r-6,y+r+4,x+r+6,y+r+4);
    }
    windowPane(-56,-105,12); windowPane(-101,-47,15);
    windowPane(38,-44,19); windowPane(99,-44,19);
    c.fillStyle='#271d31'; c.fillRect(-71,-65,42,65);
    c.fillStyle='#9b3836'; c.fillRect(-66,-60,32,60);
    circle(-50,-44,11,'#126149'); circle(-50,-44,5,'#8b2931');
    circle(-39,-26,2.5,'#ffcd64');
    for(let i=0;i<29;i++) {
      const x=-146+i*10, y=x<31 ? -153+Math.abs(x+55)*.88 : -76;
      const color=['#ff7772','#ffdc75','#73ffd1','#ffe6ac'][i%4];
      glow(x,y,10,color+'a0'); circle(x,y,2.4,color);
    }
    glow(-49,4,55,'#ffd0709c');
    pine(191,24,264,'#093442','#6795a9');
    for(let i=0;i<36;i++) {
      const p=i/36, x=191+(8+p*44)*Math.sin(p*32), y=-202+201*p;
      const color=['#ff6163','#ffe096','#6de8ce','#ffb75f'][i%4];
      glow(x,y,12,color+'ca'); circle(x,y,2.8,color);
    }
    glow(191,-239,34,'#ffba4bda'); star(191,-239,17,'#fff4a2');
    c.restore();

    for(const side of [0,1]) {
      for(let i=0;i<3;i++) {
        const x=side ? W-i*W*.033 : i*W*.052;
        const height=(side?490:600)-i*117;
        pine(x,940+random()*100,height,'#071d36','#43658c');
      }
    }
    c.fillStyle=gradient(872,1020,'#7596c2','#2c466e');
    c.beginPath(); c.moveTo(0,855);
    c.bezierCurveTo(.15*W,840,.29*W,970,.53*W,1010);
    c.lineTo(0,1010); c.fill();

    for(const bucket of buckets) bucket.flakes.length=0;
    const count=Math.min(740,Math.ceil(.34*W));
    for(let i=0;i<count;i++) {
      const depth=random();
      const radius=.8+depth*depth*2.6;
      const bucket=Math.min(4,Math.floor((radius-.8)/2.6*5));
      buckets[bucket].flakes.push({x:random(),y:random(),phase:random()*tau,
                                  speed:20+depth*63,radius});
    }
  }

  return {
    renderer:'2d',
    draw(time,w,h) {
      if (!scene || w!==scene.width || h!==scene.height) {
        canvas.width=w; canvas.height=h;
        paint(w,h);
      }
      out.drawImage(scene,0,0);
      const scale=h/1000, W=w/scale;
      out.fillStyle='#f1fbff';
      for(const bucket of buckets) {
        if (!bucket.flakes.length) continue;
        out.globalAlpha=bucket.alpha;
        out.beginPath();
        for(const f of bucket.flakes) {
          const drift=time*(12+f.radius*5)+19*Math.sin(f.phase+.92*time);
          const x=(f.x*W+drift+24)%(W+12)-6;
          const y=(f.y*1000+time*f.speed+8*Math.cos(f.phase+time)+10)%1010-5;
          const px=x*scale, py=y*scale, pr=Math.max(.55,f.radius*scale);
          out.moveTo(px+pr,py);
          out.arc(px,py,pr,0,tau);
        }
        out.fill();
      }
      out.globalAlpha=1;
    },
    dispose() {
      if (scene) scene.width=scene.height=0;
      scene=null;
      for(const bucket of buckets) bucket.flakes.length=0;
    }
  };
}
