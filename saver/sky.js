// A full-screen shader supplies the sky and moves two painted scenery layers.
// Only the scenery textures need to be rebuilt when the viewport changes.
function createWinterSky(canvas) {
    const gl = canvas.getContext('webgl2', {
        alpha: false, antialias: false, depth: false, stencil: false,
        failIfMajorPerformanceCaveat: true
    });
    if (!gl) throw new Error('Hardware WebGL2 is unavailable');
    const textures = [], programs = [];
    let width = 0, height = 0, disposed = false;
    function dispose() {
        if (disposed) return;
        disposed = true;
        gl.useProgram(null);
        textures.forEach(texture => gl.deleteTexture(texture));
        programs.forEach(program => gl.deleteProgram(program));
    }
    function program(vertex, fragment) {
        const p = gl.createProgram();
        programs.push(p);
        for (const [type, source] of [[gl.VERTEX_SHADER, vertex], [gl.FRAGMENT_SHADER, fragment]]) {
            const shader = gl.createShader(type);
            gl.shaderSource(shader, source);
            gl.compileShader(shader);
            gl.attachShader(p, shader);
            gl.deleteShader(shader);
            if (!gl.getShaderParameter(shader, gl.COMPILE_STATUS))
                throw new Error(gl.getShaderInfoLog(shader));
        }
        gl.linkProgram(p);
        if (!gl.getProgramParameter(p, gl.LINK_STATUS)) throw new Error(gl.getProgramInfoLog(p));
        return { p, size: gl.getUniformLocation(p, 'size'), time: gl.getUniformLocation(p, 'time') };
    }

    let sky, flakes;
    try {
        sky = program(`#version 300 es
        void main() {
            vec2 xy = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
            gl_Position = vec4(xy*2.-1.,0.,1.);
        }`, `#version 300 es
        precision highp float;
        uniform sampler2D peaks, forest;
        uniform vec2 size;
        uniform float time;
        out vec4 color;

        float hash(vec2 p) {
            vec3 q = fract(vec3(p.xyx)*vec3(.1031,.1030,.0973));
            q += dot(q,q.yzx+33.33);
            return fract((q.x+q.y)*q.z);
        }
        float stars(vec2 p,float grid,float scale) {
            vec2 cells = p*grid;
            vec2 id = floor(cells);
            float n = hash(id);
            vec2 offset = .18+.64*vec2(hash(id+7.3),hash(id+19.4));
            vec2 d = (fract(cells)-offset)*scale;
            float radius = .32+.85*n;
            float aa = 550./size.y;
            float core = 1.-smoothstep(max(0.,radius-aa),radius+aa,length(d));
            float sparkle = max(0.,n-.94)*9.*exp(-1.1*min(abs(d.x),abs(d.y))-.32*length(d));
            return (.74+.26*sin(time*(.7+n)+n*72.))*smoothstep(.57,1.,n)*(core+sparkle);
        }
        vec3 aurora(float x,float y,float t) {
            // Each curtain has a sharply defined lower edge and vertical rays.
            // The distant folds move more slowly and bleed from jade to violet.
            vec3 glow = vec3(0.);
            for (int i=0;i<4;i++) {
                float k = float(i);
                float u = x+.055*k+.019*t;
                float fold = sin(5.3*u+.83*sin(3.4*u-t*.23)+k*.8);
                float ripple = sin(17.*u+2.4*fold+t*.24);
                float edge = .305-.045*k+.088*fold+.021*ripple+.009*sin(36.*u+ripple);
                float h = edge-y;
                float rays = .68+.16*sin(119.*u+6.*ripple)+.10*sin(237.*u+fold*11.)
                                     +.06*sin(463.*u+2.*ripple);
                float veil = smoothstep(-.025,.012,h)*exp(-max(0.,h)*10.);
                float lip = exp(-abs(h)*85.);
                vec3 tint = mix(vec3(.05,.99,.64),vec3(.17,.56,1.),
                                .5+.5*sin(4.7*u+.65*k+t*.18));
                tint = mix(tint,vec3(.58,.21,.93),smoothstep(.025,.24,h+.024*k));
                glow += tint*(veil*rays+.24*lip)*(.52-.073*k);
            }
            return glow;
        }
        vec3 night(vec2 uv,float aspect,float drift) {
            vec2 p = vec2((uv.x-.5)*aspect,uv.y);
            vec3 c = mix(vec3(.012,.032,.115),vec3(.11,.255,.46),smoothstep(0.,.63,uv.y));
            c += vec3(.38,.18,.23)*smoothstep(.38,.72,uv.y);
            c += vec3(.13,.21,.23)*exp(-17.*abs(.54-uv.y));
            c += aurora(p.x+drift*.002,p.y,time)*(.93-.5*smoothstep(.56,.95,uv.x));
            c += vec3(.79,.91,1.)*(stars(p,24.,42.)+.52*stars(p,57.,30.));

            vec2 m = (uv-vec2(.773,.19))*vec2(aspect,1.);
            float r = length(m);
            float aa = 1.2/size.y;
            float crescent = (1.-smoothstep(.050-aa,.050+aa,r))
                           *smoothstep(.045-aa,.045+aa,length(m+vec2(.021,.013)));
            c += vec3(.35,.61,.9)*(.24*exp(-8.*r)+.32*exp(-33.*abs(r-.045)));
            c = mix(c,vec3(1.,.976,.822),crescent);

            // A short meteor with a fading tail, well behind the snow.
            float pass = floor((time+1.)/23.);
            float age = mod(time+1.,23.);
            if (age<2.) {
                vec2 v = normalize(vec2(1.,.47));
                vec2 q = p-vec2((hash(vec2(pass,9.))-.68)*aspect,.035)-v*(age*.23);
                float along = dot(q,v);
                float distance = abs(dot(q,vec2(v.y,-v.x)));
                float trail = exp(-distance*1000.+min(along,0.)*20.)*(1.-smoothstep(0.,.002,along));
                c += vec3(.69,.96,1.)*(trail+exp(-length(q)*350.))*sin(age*1.5708);
            }
            return c;
        }
        void main() {
            vec2 uv = vec2(gl_FragCoord.x,size.y-gl_FragCoord.y)/size;
            float aspect = size.x/size.y;
            float drift = sin(.061*time)+.24*sin(.111*time);
            vec2 st = vec2((uv.x*aspect+.04)/(aspect+.08),uv.y);
            vec4 front = texture(forest,st+vec2(.021*drift/(aspect+.08),0.));
            vec4 back = texture(peaks,st+vec2(.007*drift/(aspect+.08),0.));
            vec3 c = vec3(0.);
            if (uv.y<.77) c = night(uv,aspect,drift);
            c = back.rgb+(1.-back.a)*c;
            c = front.rgb+(1.-front.a)*c;
            float fire = .054*sin(time*2.4)+.028*sin(time*4.81);
            c += vec3(1.,.63,.18)*fire*smoothstep(.21,.73,front.r-front.b);
            c *= 1.-.29*dot(uv-.5,uv-.5);
            color = vec4(c+(hash(gl_FragCoord.xy)-.5)/255.,1.);
        }`);

        flakes = program(`#version 300 es
        precision highp float;
        uniform vec2 size;
        uniform float time;
        out vec3 snow;
        float random(uint i) {
            i ^= i >> 16;
            i *= 0x7feb352du;
            i ^= i >> 15;
            i *= 0x846ca68bu;
            i ^= i >> 16;
            return float(i)/4294967296.;
        }
        void main() {
            uint id = uint(gl_VertexID)*4u+1u;
            float z = random(id);
            z = z*z*z;
            float phase = random(id+1u)*6.283185;
            float a = size.x/size.y;
            float y = random(id+2u)-time*(.026+.12*z)*(.7+.5*random(id+3u));
            float x = a*random(id+3u)+(.18+z)*(.035*time+.14*sin(time*.28)
                         +.022*sin(phase+time*.97)+.037*sin(phase+time*.45));
            vec2 pos = mod(vec2(x,y)+.03,vec2(a,1.)+.06)-.03;
            gl_Position = vec4(2.*pos/vec2(a,1.)-1.,0.,1.);
            float nearLens = smoothstep(.89,1.,z);
            gl_PointSize = max(1.6,(1.9+6.*z+13.*nearLens)*size.y/1080.);
            snow = vec3(.3+.62*z,nearLens,.84+.16*sin(phase+time*1.8));
        }`, `#version 300 es
        precision highp float;
        in vec3 snow;
        out vec4 color;
        void main() {
            float r = length(gl_PointCoord*2.-1.);
            float coverage = 1.-smoothstep(.16,.99,r);
            float alpha = coverage*snow.x*snow.z*(1.-.75*snow.y);
            color = vec4(vec3(.88,.965,1.)*alpha,alpha);
        }`);
        gl.useProgram(sky.p);
        for (const name of ['peaks','forest']) {
            gl.uniform1i(gl.getUniformLocation(sky.p,name),textures.length);
            textures.push(gl.createTexture());
        }
    } catch (error) {
        dispose();
        throw error;
    }

    function scenery(w,h) {
        const image = canvas.ownerDocument.createElement('canvas');
        const limit = Math.min(4096,gl.getParameter(gl.MAX_TEXTURE_SIZE));
        const unit = Math.min(h,2160,limit/(w/h+.08));
        image.width = Math.round((w/h+.08)*unit);
        image.height = Math.round(unit);
        const g = image.getContext('2d');
        const W = 1000*w/h, left = -40, right = W+40;
        g.setTransform(image.width/(W+80),0,0,image.height/1000,40*image.width/(W+80),0);
        let seed = 182411;
        function rand() {
            seed = (Math.imul(1664525,seed)+1013904223)>>>0;
            return seed/4294967296;
        }
        function upload(layer) {
            gl.activeTexture(gl.TEXTURE0+layer);
            gl.bindTexture(gl.TEXTURE_2D,textures[layer]);
            gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MIN_FILTER,gl.LINEAR);
            gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_WRAP_S,gl.CLAMP_TO_EDGE);
            gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_WRAP_T,gl.CLAMP_TO_EDGE);
            gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL,true);
            gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA,gl.RGBA,gl.UNSIGNED_BYTE,image);
        }
        function fade(y,bottom,a,b) {
            const grad = g.createLinearGradient(0,y,0,bottom);
            grad.addColorStop(0,a);
            grad.addColorStop(1,b);
            return grad;
        }
        function shape(fill,...p) {
            g.fillStyle = fill;
            g.beginPath();
            g.moveTo(p[0],p[1]);
            for (let i=2;i<p.length;i+=2) g.lineTo(p[i],p[i+1]);
            g.closePath();
            g.fill();
        }
        function oval(x,y,rx,ry,fill) {
            g.fillStyle = fill;
            g.beginPath();
            g.ellipse(x,y,rx,ry,0,0,Math.PI*2);
            g.fill();
        }
        function glow(x,y,rx,ry,tint) {
            g.save();
            g.translate(x,y);
            g.scale(rx,ry);
            const grad = g.createRadialGradient(0,0,0,0,0,1);
            grad.addColorStop(0,tint);
            grad.addColorStop(1,'rgba(255,157,64,0)');
            g.fillStyle = grad;
            g.fillRect(-1,-1,2,2);
            g.restore();
        }

        // Vary the outline at several scales, then split the ridges into
        // moonlit faces and shadowed gullies. Keep the central valley open.
        function ridge(layer,rock,shade,snow) {
            let x = left-60, y = 560+layer*56;
            const base = 790+layer*40;
            const face = fade(440,base,rock,shade);
            while (x<right) {
                const X = x+34+rand()*75;
                const u = X/W;
                const Y = 491+layer*60+rand()*92+64*Math.sin(u*9-3.1+layer*.6);
                const split = x+rand()*135-80;
                shape(face,x-1,y,X,Y,X+110,base,x-110,base);
                shape(Y<y?rock:shade,x,y,X,Y,split,base);
                let prevX=x, prevY=y;
                for (let k=1;k<=11;k++) {
                    const a = k/11;
                    const nx = x+(X-x)*a;
                    const ny = y+(Y-y)*a+(k===11?0:(rand()-.5)*14);
                    const drop = (Y<y?33:60)*(.18+rand());
                    const dx = drop*(split-nx)/(base-ny);
                    shape(Y<y?shade:rock,prevX,prevY,nx,ny,split,base);
                    shape(Y<y?snow[0]:snow[1],prevX-.3,prevY,nx,ny,
                          nx+dx,ny+drop,prevX+dx*.32,prevY+drop*.27);
                    prevX=nx;
                    prevY=ny;
                }
                x=X;
                y=Y;
            }
        }
        ridge(0,'#505f9f','#495185',['#91a9da','#e3dcf6']);
        ridge(1,'#334d87','#253a70',['#768dc9','#b1cbee']);
        g.fillStyle = fade(492,731,'rgba(93,123,211,0)','rgba(127,167,222,.8)');
        g.fillRect(left,492,W+80,320);
        function grove(base,slope,treeHeight,tint) {
            for (let x=left-10;x<right+10;x+=3+rand()*5) {
                const y = base+slope*Math.sin(5*x/W-1.1)+11*Math.sin(x/73);
                const a = treeHeight*(.26+.78*rand());
                g.fillStyle = tint;
                g.fillRect(x-1,y,12,1010-y);
                shape(tint,x,y-a,x-a*.19,y+6,x+a*.19,y+6);
            }
        }
        grove(657,48,55,'#375781');
        grove(698,49,74,'#203961');
        upload(0);
        g.clearRect(left-1,0,W+82,1000);

        // A broad bank and a curving ribbon of blue shade lead to the cabin.
        const cabinX = W*.665, houseScale = Math.min(1.25,W/1140);
        g.fillStyle = fade(712,1000,'#b0d8f9','#42599c');
        g.beginPath();
        g.moveTo(left,711);
        g.bezierCurveTo(W*.19,609,W*.39,874,right,677);
        g.lineTo(right,1000);
        g.lineTo(left,1000);
        g.fill();
        g.fillStyle = fade(764,1050,'#728ec8','#1d387d');
        g.beginPath();
        g.moveTo(cabinX,768);
        g.bezierCurveTo(W*.32,816,W*.84,885,W*.27,1000);
        g.lineTo(W*.50,1000);
        g.bezierCurveTo(W*.85,878,W*.36,813,cabinX+42,768);
        g.fill();
        for (let i=0;i<W*1.6;i++) {
            const y = 784+rand()*220;
            oval(rand()*W,y,rand()*2+.25,rand()+.25,rand()<.6?'#cfe6ff59':'#22438530');
        }

        function fir(x,y,h,lit=false) {
            const dark = h>285?'#071933':'#10264a';
            oval(x-h*.065,y,h*.27,h*.034,'#152e6355');
            g.fillStyle = dark;
            g.fillRect(x-h*.018,y-h*.87,h*.036,h*.88);
            for (let level=0;level<11;level++) {
                const d = .84-level*.075;
                const center = y-h+h*d;
                const reach = (.055+d*.23)*h;
                for (const side of [-1,1]) {
                    const r = reach*side*(.79+.29*rand());
                    const tip = center+h*(.045+rand()*.035);
                    shape(dark,x,center-h*.093,x+r*.63,center+h*.01,x+r,tip,
                          x+r*.6,tip-h*.012,x+r*.65,tip+h*.02,x,tip-h*.01);
                    const cap = side>0?'#a0c6ec':'#6284ba';
                    shape(cap,x,center-h*.095,x+r*.73,center+.024*h,x+r,tip,
                          x+r*.54,center+.028*h,x+r*.28,center+.008*h,x,center-h*.041);
                    for (let j=0;j<4;j++) {
                        const f = .17+.17*j;
                        oval(x+r*f,center+h*(f*.125-.062),h*.026,h*.019,cap);
                    }
                    if (lit && level%2===0) {
                        for (let j=0;j<3;j++) {
                            const dx = r*(.14+j*.32), cy = center+h*(.045-.022*j);
                            glow(x+dx,cy,9,9,'#ff882aaa');
                            oval(x+dx,cy,1.8,1.8,j===1?'#ffe3a0':'#ffd265');
                        }
                    }
                }
            }
        }
        for (let i=0;i<W/23;i++) {
            const x=rand()*W;
            if (Math.abs(x-cabinX)<130*houseScale) continue;
            const y=715+40*Math.sin(x/W*Math.PI)+rand()*20;
            fir(x,y,52+rand()*125);
        }

        function cabin(x,y,s) {
            g.save();
            g.translate(x,y);
            g.scale(s,s);
            oval(-9,3,135,10,'#334a833d');
            glow(3,4,164,43,'#ffbc71c9');
            g.fillStyle='#533039';
            g.fillRect(-85,-61,173,62);
            shape('#8d4937',-85,0,-85,-65,-35,-111,18,-64,18,0);
            g.fillStyle='#352237';
            for (let i=-51;i<0;i+=7) g.fillRect(-85,i,173,1.6);
            g.fillRect(46,-122,15,55);
            g.fillStyle='#d2edff';
            g.fillRect(43,-126,21,6);
            shape('#182846',-40,-115,42,-115,101,-56,14,-56);
            shape('#94b9e4',-36,-119,43,-119,100,-64,13,-64);
            shape('#effaff',-103,-58,-36,-123,28,-62,21,-57,-36,-108,-96,-51);
            g.fillStyle='#381f29';
            g.fillRect(-48,-40,25,41);
            function windowPane(cx,cy,w,h) {
                glow(cx,cy,w*2.2,h*1.6,'#ff9924c9');
                g.fillStyle='#3c1f2b';
                g.fillRect(cx-w*.5-2,cy-h*.5-2,w+4,h+4);
                g.fillStyle=fade(cy-h*.5,cy+h*.5,'#ffac37','#fff8b0');
                g.fillRect(cx-w*.5,cy-h*.5,w,h);
                g.fillStyle='#9a4826';
                g.fillRect(cx-.8,cy-h*.5,1.6,h);
                g.fillRect(cx-w*.5,cy-.7,w,1.4);
                g.fillStyle='#bddff5';
                g.fillRect(cx-w*.5-3,cy+h*.5+1,w+6,3);
            }
            for (const cx of [-67,-4,38,70]) windowPane(cx,-29,16,20);
            windowPane(-36,-70,14,16);
            windowPane(-36,-26,14,13);
            for (let i=0;i<31;i++) {
                const xx=-95+6.3*i, yy=-52-Math.max(0,55-Math.abs(xx+36)*.94);
                oval(xx,yy,1.7,1.7,i%3===0?'#ff6862':'#ffe285');
            }
            g.restore();
        }
        cabin(cabinX,768,houseScale);
        fir(cabinX+137*houseScale,784,230*houseScale,true);
        fir(W*.18,833,255);
        fir(W*.093,862,324);
        fir(W*.96,892,357);
        fir(8,954,454,true);
        fir(W-4,966,440);
        g.fillStyle = fade(886,1000,'#83a4db','#284479');
        g.beginPath();
        g.moveTo(left,890);
        g.bezierCurveTo(W*.23,889,W*.39,1130,right,895);
        g.lineTo(right,1000);
        g.lineTo(left,1000);
        g.fill();
        upload(1);
        gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL,false);
        image.width = image.height = 0;
    }

    function draw(seconds,w,h) {
        if (disposed) return;
        w = Math.max(1,Math.round(w));
        h = Math.max(1,Math.round(h));
        if (w!==width || h!==height) {
            canvas.width = w;
            canvas.height = h;
            gl.viewport(0,0,w,h);
            scenery(w,h);
            width = w;
            height = h;
        }
        function use(pass) {
            gl.useProgram(pass.p);
            gl.uniform2f(pass.size,w,h);
            gl.uniform1f(pass.time,seconds);
        }
        gl.disable(gl.BLEND);
        use(sky);
        gl.drawArrays(gl.TRIANGLES,0,3);
        gl.enable(gl.BLEND);
        gl.blendFunc(gl.ONE,gl.ONE_MINUS_SRC_ALPHA);
        use(flakes);
        gl.drawArrays(gl.POINTS,0,Math.min(12500,Math.round(2300*w/h)));
    }
    return {draw,dispose,renderer:gl.getParameter(gl.RENDERER)};
}
