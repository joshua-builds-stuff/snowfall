// The night scene and this transparent layer share the same clock and CSS coordinates.
var drawFestivities = (() => {
    const tau = Math.PI * 2;
    const { sin, cos, min, max } = Math;
    const gold = '#ffd56a', cream = '#fff7dc', scarlet = '#e83439';
    const paths = new Map();
    const ease = x => (x = max(0, min(1, x)), x * x * (3 - 2 * x));

    function shape(c, data, fill, stroke, width = 1) {
        if (!paths.has(data)) paths.set(data, new Path2D(data));
        const p = paths.get(data);
        if (fill) { c.fillStyle = fill; c.fill(p); }
        if (stroke) { c.strokeStyle = stroke; c.lineWidth = width; c.stroke(p); }
    }
    function dot(c, x, y, r, color) {
        c.fillStyle = color;
        c.beginPath(); c.arc(x, y, r, 0, tau); c.fill();
    }
    const glowSprites = new Map();
    function glowSprite(color) {
        let sprite = glowSprites.get(color);
        if (sprite) return sprite;
        sprite = document.createElement('canvas');
        sprite.width = sprite.height = 64;
        const g = sprite.getContext('2d');
        const grad = g.createRadialGradient(32, 32, 0, 32, 32, 32);
        const fade = /^#[0-9a-f]{6}$/i.test(color) ? color + '00' : 'rgba(0,0,0,0)';
        grad.addColorStop(0, color);
        grad.addColorStop(1, fade);
        g.fillStyle = grad;
        g.beginPath(); g.arc(32, 32, 32, 0, tau); g.fill();
        glowSprites.set(color, sprite);
        return sprite;
    }
    function glow(c, x, y, radius, color) {
        if (!(radius > 0)) return;
        c.drawImage(glowSprite(color), x - radius, y - radius, radius * 2, radius * 2);
    }
    function star(c, x, y, r, color) {
        c.save(); c.translate(x, y); c.scale(r, r);
        shape(c, 'M0 -1 Q.08 -.07 .78 0 Q.08 .07 0 1 Q-.08 .07 -.78 0 Q-.08 -.07 0 -1', color);
        c.restore();
    }

    // Paint fir needles and the wire once per size. Only the bulbs need a clock.
    let border;
    function makeStrand(length, top, density) {
        const image = document.createElement('canvas');
        image.width = Math.ceil(length * density); image.height = Math.ceil(44 * density);
        const c = image.getContext('2d');
        c.scale(density, density);
        const swags = max(1, Math.round(length / 232));
        const wire = x => 5 + (top ? 8 : 3) * sin(Math.PI * swags * x / length) ** 2;
        c.lineCap = 'round';
        for (const [layer, color] of ['#102e29', '#134539', '#287051', '#5ca37c'].entries()) {
            c.strokeStyle = color; c.lineWidth = [7, 3.8, 2, 1][layer];
            c.beginPath();
            for (let x = 0; x < length; x += 2.5) {
                const y = wire(x), dx = 6 + 3 * sin(x * 13 + layer);
                const dy = (layer ? 4 : 1) + 3 * cos(x * 7 + layer);
                c.moveTo(x, y); c.lineTo(x + dx, y + dy);
                c.moveTo(x, y); c.lineTo(x + dx + 2, y - dy);
            }
            c.stroke();
        }
        for (let i = 1; i < swags; ++i) {
            const x = i * length / swags;
            dot(c, x - 3, 8, 2.6, '#bd1838'); dot(c, x + 2, 9, 2.6, '#f34c48');
            dot(c, x, 12, 2.3, '#d12338'); dot(c, x + 1.4, 8, .8, cream);
        }
        const bulbs = [], start = top ? 0 : 22, count = Math.round((length - start) / 32);
        for (let i = 0; i < count; ++i) {
            const x = start + (i + .5) * (length - start) / count, y = wire(x) + 8;
            c.fillStyle = '#162e27'; c.fillRect(x - 2.6, y - 7, 5.2, 6);
            bulbs.push({ x, y });
        }
        return { image, bulbs, length };
    }
    function lights(c, w, h, t, density) {
        if (!border || border.w !== w || border.h !== h || border.density !== density) {
            if (border) {
                border.top.image.width = border.top.image.height = 0;
                border.side.image.width = border.side.image.height = 0;
            }
            border = { w, h, density, top: makeStrand(w, true, density), side: makeStrand(h, false, density) };
        }
        const colors = ['#ff4460', '#ffe276', '#34edb1', '#72caff', '#ff7c42', '#d59aff'];
        function strand(edge, start, direction) {
            c.drawImage(edge.image, 0, 0, edge.length, 44);
            for (let i = 0; i < edge.bulbs.length; ++i) {
                const { x, y } = edge.bulbs[i], id = start + direction * i;
                const beat = .5 + .5 * cos(id * .57 - t * 3.2);
                const power = .32 + .5 * beat ** 2 + .18 * sin(t * 1.6 + id * 4) ** 2;
                const color = colors[id % colors.length];
                c.globalAlpha = power * .66;
                glow(c, x, y, 12 + 8 * power, color);
                c.globalAlpha = .5 + power * .5;
                c.fillStyle = color;
                c.beginPath(); c.ellipse(x, y, 3.3, 4.6, .15 * sin(id), 0, tau); c.fill();
                dot(c, x - .8, y - 1, 1.4, cream);
                if (power > .91) star(c, x, y, 8 * (power - .91) / .09, cream);
            }
            c.globalAlpha = 1;
        }
        const n = border.side.bulbs.length;
        c.save(); c.transform(0, 1, 1, 0, 0, 0); strand(border.side, n - 1, -1); c.restore();
        c.save(); c.transform(0, 1, -1, 0, w, 0); strand(border.side, n + border.top.bulbs.length, 1); c.restore();
        strand(border.top, n, 1);
    }

    function parcel(c, x, y, rotation, color, ribbon) {
        c.save(); c.translate(x, y); c.rotate(rotation);
        c.fillStyle = color; c.fillRect(-8, -7, 16, 14);
        c.fillStyle = '#1d12264d'; c.fillRect(-8, -4, 16, 2);
        c.fillStyle = color; c.fillRect(-9, -8, 18, 4);
        c.fillStyle = ribbon; c.fillRect(-1.6, -8, 3.2, 15); c.fillRect(-8, 0, 16, 2);
        shape(c, 'M0 -8 C-12 -10 -6 -18 0 -8 C6 -18 12 -10 0 -8', null, ribbon, 1.7);
        c.restore();
    }

    function santa(c, t, wave) {
        // Curled runners and the far side of the sleigh.
        shape(c, 'M-36 12 L-41 26 M23 13 L29 26 M-52 26 H38 Q57 26 55 14 Q52 8 48 13', null, '#9d4b25', 5);
        shape(c, 'M-36 10 L-41 25 M23 12 L29 25 M-52 25 H38 Q57 25 55 13 Q52 7 48 12', null, gold, 3);
        shape(c, 'M-54 -12 Q-21 0 44 -9 L35 12 H-36Z', '#760f25');
        parcel(c, -40, -27, -.46, '#5ac196', gold);
        parcel(c, -22, -31, .24, '#a44776', cream);
        shape(c, 'M-50 -1 Q-60 -30 -31 -28 Q-13 -31 -7 -6 L-8 2Z', '#197256');
        shape(c, 'M-48 -8 Q-51 -20 -39 -23', null, '#4dc298', 3);
        shape(c, 'M-17 -3 Q-19 -27 -6 -31 Q12 -36 20 -4Z', scarlet);
        shape(c, 'M-15 -7 L18 -11', null, '#4b2531', 5);
        c.fillStyle = gold; c.fillRect(3, -12, 7, 6);
        // A mitten lifts and waves while the other arm holds the reins.
        c.save(); c.translate(-10, -21); c.rotate(wave * (1.55 + .24 * sin(7 * t)));
        shape(c, 'M0 0 Q-4 4 -13 8', null, '#b41632', 10);
        dot(c, -13, 8, 5, cream); dot(c, -18, 9, 4.9, '#27644a'); dot(c, -17, 5, 2.7, '#367a58');
        c.restore();
        dot(c, 3, -36, 12, '#ffc392');
        shape(c, 'M-8 -39 Q-15 -20 5 -14 Q19 -15 18 -32 Q12 -28 8 -32 Q2 -28 -8 -39', cream);
        dot(c, 8, -37, 1.5, '#392032'); dot(c, 14, -33, 3.2, '#ff8260');
        shape(c, 'M-12 -41 Q-7 -55 -24 -46 Q-1 -69 13 -43Z', '#e62c3d');
        shape(c, 'M-11 -40 Q2 -45 13 -42', null, cream, 5);
        dot(c, -24, -46 + sin(t * 5), 4.5, cream);
        shape(c, 'M1 -18 Q7 -13 21 -16', null, '#ef3440', 8);
        dot(c, 18, -16, 4.6, cream); dot(c, 23, -16, 4.2, '#24604a');
        // A lacquered shell with a brass lip and a gilt star.
        shape(c, 'M-57 -19 C-45 -2 25 2 40 -14 Q49 -24 51 -16 Q52 -10 45 -10 Q38 17 22 18 H-30 Q-46 18 -57 -19', '#c81832', '#832039', 2);
        shape(c, 'M-47 -7 Q-26 4 34 -4 Q25 9 -32 8Z', '#f34042');
        shape(c, 'M-57 -19 C-45 -2 25 2 40 -14 Q49 -24 51 -16 Q52 -10 45 -10 M-36 16 Q-34 18 -25 18 H22', null, gold, 3);
        star(c, -4, 7, 8, '#fff0aa');
    }

    function deer(c, t, lead) {
        // Alternating shoulder, knee and hoof angles give a galloping stride.
        for (const side of [-1, 1]) for (const end of [-1, 1]) {
            const reach = end * (11 + 10 * side * sin(t)), lift = 5 * side * cos(t);
            c.beginPath(); c.moveTo(end * 10, 2); c.lineTo(reach, 11 + lift);
            c.lineTo(reach - 6, 17 + lift); c.strokeStyle = side < 0 ? '#6f372b' : '#ac5932';
            c.lineWidth = 4; c.stroke(); dot(c, reach - 6, 17 + lift, 2.4, '#40222e');
        }
        shape(c, 'M-17 -2 Q-30 -11 -22 -12 Q-17 -11 -15 -6', cream);
        shape(c, 'M-18 -4 C-12 -17 8 0 13 -15 L17 -24 L24 -21 Q20 3 10 7 Q-22 13 -18 -4', '#ab5930');
        shape(c, 'M-12 -2 Q4 6 16 -6 Q13 11 -8 7Z', '#edb36b');
        for (let i = 0; i < 3; ++i) dot(c, -11 + 4 * i, -5 + i % 2, 1.4, '#ffcf89');
        shape(c, 'M12 -10 L21 -6', null, '#f33237', 4); dot(c, 20, -5, 2.7, gold);
        shape(c, 'M18 -22 Q8 -29 8 -39 M11 -31 L1 -34 M9 -35 L4 -39 M21 -23 L18 -36 M19 -31 L24 -37', null, '#f1b16c', 2.6);
        shape(c, 'M16 -22 Q2 -29 5 -19 L15 -17 Q15 -10 31 -15 Q38 -19 29 -20 Q21 -31 16 -22', '#b96735');
        dot(c, 23, -21, 2, '#371e20'); dot(c, 23.5, -21.5, .7, cream);
        if (lead) glow(c, 33, -18, 13, '#ff5029');
        dot(c, 33, -18, 3.4, lead ? '#ff322e' : '#3e2130');
        dot(c, 34, -19, 1, cream);
    }

    function flight(c, t, w, h) {
        // Start in view. Later flights alternate direction, with a brief quiet sky.
        const pass = Math.floor((t + 7) / 27), elapsed = (t + 7) % 27;
        if (elapsed >= 22) return;
        const mode = pass % 4, center = w * (.5 + .11 * sin(pass * 13));
        if (pass % 2) { c.translate(w, 0); c.scale(-1, 1); }
        const radius = mode === 1 ? min(124, h * .13) : 0;
        const speed = (w + 640 + tau * radius) / 22, distance = speed * elapsed - 270;
        // A loop adds arc length to the route. Follow its tangent separately
        // for each animal, the sleigh, the tow line and the stardust.
        function point(d) {
            const a = radius ? max(0, min(tau, (d - center) / radius)) : 0;
            const x = d + radius * (sin(a) - a);
            const u = (x - center) / min(w * .42, 600);
            const bank = Math.abs(u) < 1 ? .5 + .5 * cos(Math.PI * u) : 0;
            const depth = mode === 2 ? bank : 0;
            const y = h * (.235 + .041 * sin(tau * (x / w - .77)));
            return {
                x, y: y + bank * (radius ? h * .185 : 0) + radius * (cos(a) - 1)
                    + depth * h * (.115 + .08 * sin(u * tau)),
                zoom: 1 + .38 * depth + .13 * sin(a)
            };
        }
        function pose(offset, bounce, draw) {
            const p = point(distance + offset), q = point(distance + offset + .5);
            c.save(); c.translate(p.x, p.y); c.rotate(Math.atan2(q.y - p.y, q.x - p.x));
            c.scale(p.zoom, p.zoom); c.translate(0, bounce); draw(); c.restore();
        }
        const warm = mode === 2, trail = warm ? 264 : 186;
        c.save();
        for (let k = 0; k < 64; ++k) {
            const age = (k * .618034 + t * (.51 + .05 * (k % 5))) % 1;
            const p = point(distance - 46 - age * trail);
            const x = p.x, y = p.y + 19 + age * 27 * sin(k * 173) + 6 * sin(age * 9 - t * 4);
            c.globalAlpha = (1 - age) ** 1.4;
            if (warm && k % 2 === 0) glow(c, x, y, 20 - 11 * age, '#ff721b');
            if (k % 4 === 0) star(c, x, y, 3 + 3 * cos(t * 4 + k), cream);
            else dot(c, x, y, 1.6 - age, k % 3 ? gold : cream);
        }
        c.restore();

        if (mode === 0 || mode === 3) {
            const wraps = [scarlet, '#2aa980', '#9272e0', '#23aede', '#dd496d'];
            for (let i = 0; i < 9; ++i) {
                const launch = w * .19 + i * w * .074;
                const dt = (distance - launch) / speed;
                if (dt < 0 || dt >= 3.4) continue;
                const p = point(launch), x = p.x - 33 + dt * (speed * .4 + 17 * cos(i * 6.3 + pass));
                const y = p.y - 25 - dt * (72 + 18 * sin(i)) + 57 * dt * dt;
                c.save(); c.globalAlpha = ease((3.4 - dt) / .84);
                parcel(c, x, y, (i % 2 ? 1 : -1) * dt * (1.1 + .13 * i), wraps[i % wraps.length], i % 2 ? cream : gold);
                for (let j = 0; j < 3; ++j) star(c, x + 12 * sin(dt * 5 + j * 2), y - 12 - 8 * j, 2.7, gold);
                c.restore();
            }
        }
        c.strokeStyle = gold; c.lineWidth = 1.6; c.beginPath();
        for (let i = 0; i <= 26; ++i) {
            const p = point(distance + 23 + i * 6);
            const y = p.y - 16 + 5 * sin(Math.PI * i / 26);
            if (i === 0) c.moveTo(p.x, y);
            else c.lineTo(p.x, y);
        }
        c.stroke();
        const wave = ease(1 - Math.abs(distance / w - .34) * 8);
        pose(0, 1.8 * sin(3 * t), () => santa(c, t, wave));
        pose(98, -9 + 3 * sin(t * 5), () => deer(c, t * 6, false));
        pose(169, -12 + 3 * sin(t * 5 + 1), () => deer(c, t * 6 + 1.6, true));
    }

    function drawFestivities(ctx, seconds, cssWidth, cssHeight) {
        if (!(cssWidth > 0 && cssHeight > 0)) return;
        const scale = min(cssWidth / 1360, cssHeight / 850);
        const w = cssWidth / scale, h = cssHeight / scale;
        const density = min(3, max(.5, scale * ctx.canvas.width / cssWidth));
        ctx.save(); ctx.scale(scale, scale); ctx.lineCap = ctx.lineJoin = 'round';
        ctx.save(); flight(ctx, seconds, w, h); ctx.restore();
        lights(ctx, w, h, seconds, density);
        ctx.restore();
    }
    drawFestivities.dispose = () => {
        if (border) {
            border.top.image.width = border.top.image.height = 0;
            border.side.image.width = border.side.image.height = 0;
            border = null;
        }
        for (const sprite of glowSprites.values()) sprite.width = sprite.height = 0;
        glowSprites.clear();
    };
    return drawFestivities;
})();
