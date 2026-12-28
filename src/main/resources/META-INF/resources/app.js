{ // as long as a page holds this line, the server stays
  const hold = () => { new WebSocket(`ws://${location.host}/here`).onclose = () => setTimeout(hold, 1000) }
  hold()
}

const $ = id => document.getElementById(id)
const sky = $('sky'), pen = sky.getContext('2d', { alpha: false }), names = $('names'), ink = names.getContext('2d'), code = $('method')
const calm = matchMedia('(prefers-reduced-motion: reduce)').matches
const look = { yaw: 0, pitch: 0.2, zoom: 1, side: 0 }
const wanted = { ...look }
const words = new TextDecoder()
let socket, touched = -1e9, started = false, running = false, editing = true, box = true, moved = false
let tour = 0, told = 0

$('run').querySelector('kbd').textContent = /Mac/.test(navigator.platform) ? '⌘ Enter' : 'Ctrl Enter'

function connect() {
  socket = new WebSocket(`ws://${location.host}/sky`)
  socket.binaryType = 'arraybuffer'
  socket.onopen = ask
  socket.onmessage = e => typeof e.data === 'string' ? hear(JSON.parse(e.data)) : arrive(e.data)
  socket.onclose = e => {
    $('run').disabled = $('open').disabled = $('start').disabled = false
    if (e.code === 4000) { say('The universe moved to another tab. Reload this page to get it back.'); return }
    say('Connection lost. Trying again.'); started = false; setTimeout(connect, 2000)
  }
}
const send = wish => { if (socket.readyState === WebSocket.OPEN) socket.send(JSON.stringify(wish)) }

/** One picture is asked for at a time, so a slow computer shows fewer of them, not older ones. */
function ask() {
  const idle = performance.now() - touched
  if (idle > 15000 && !editing) { // back to the front, where the map is easy to read
    wanted.yaw = calm ? 0 : 0.13 * Math.sin(performance.now() / 9000); wanted.pitch = 0.2
  }
  for (const k in look) look[k] += (wanted[k] - look[k]) * 0.12
  send({ look })
}

/** Shows a picture with the next refresh of the screen, and lets the server draw another one meanwhile. */
let next = null
function arrive(bytes) {
  const behind = next !== null
  next = bytes
  if (behind) return
  ask()
  requestAnimationFrame(() => { const late = next !== bytes; show(next); next = null; if (late) ask() })
}

function show(bytes) {
  const n = new DataView(bytes).getInt32(0)
  const scene = JSON.parse(words.decode(new Uint8Array(bytes, 4, n)))
  pen.putImageData(new ImageData(new Uint8ClampedArray(bytes, 4 + n), sky.width, sky.height), 0, 0)
  label(scene.labels)
  running = scene.running
  if (pair !== !!scene.twins) { pair = !!scene.twins; if (pair) { jar = null; listing = false; box = false }; document.body.classList.toggle('pair', pair); sides(); place() }
  guest(scene.visit)
  inside(editing ? null : scene.inside) // the start page is for a new method
  shape(editing ? null : scene.shapes)
  busy(scene.load, scene.narrator)
  arrange()
  if (!running) return
  $('clock').innerHTML = `${(scene.at / 1e6).toLocaleString('en', { minimumFractionDigits: scene.live ? 0 : 3, maximumFractionDigits: scene.live ? 0 : 3 })}<small>milliseconds since ${pair ? 'both JVMs' : 'the JVM'} started</small>`
  put('pace', scene.pace)
  if (scene.classes !== classes) { classes = scene.classes; grew = performance.now() }
  put('newest', scene.newest && !(scene.visit && tour) && performance.now() - grew < 4000 && `${scene.classes.toLocaleString('en')} ${scene.classes === 1 ? 'class' : 'classes'}. Newest: ${scene.newest}`)
  put('caption', editing ? '' : scene.caption || (box ? '' : $('said').textContent))
  if (tour && !scene.tour) told = tour
  tour = scene.tour
  speak(scene.voice)
  output(scene.output)
  setup(scene.setup)
  put('skip', tour ? 'End the story' : 'Skip to now')
  onward(scene.result)
  $('skip').disabled = scene.live && !tour
  document.body.classList.toggle('still', scene.paused)
  for (const b of $('moments').children) b.disabled = !scene.free
  numbers(scene.result)
}

// ---- the bits of one object
let deep = null, cells = [], over = -1
const INKS = { l: '#ff8a5e', a: '#ff6fb8', h: '#6fb4ff', c: '#c7a6ff', p: '#ffc45c', f: '#ff9a4a', s: '#6fe08a', '.': '#7d889a', '': '#fff' }
function inside(now) {
  const was = !!deep
  deep = now; cells = []
  if (eyes && deep) over = deep.over
  if (was !== !!deep) { sides(); place(); document.body.classList.toggle('deep', !!deep) }
  if (!deep) { sky.style.cursor = ''; return }
  for (const b of $('touches').children) b.disabled = !deep.ready && b.id !== 'rise'
  put('switch', deep.shines ? 'Switch it off' : 'Switch it on')
  put('star', `final class Star {\n    int planets = ${deep.planets};\n    float heat = ${deep.heat}f;\n    boolean shines = ${deep.shines};\n}`)
  put('address', deep.address || 'the JVM does not tell'); put('region', deep.region || 'not known'); put('moves', deep.moved === 0 ? 'not yet' : deep.moved === 1 ? 'once' : `${deep.moved} times`)
  if (deep.show <= 0) return
  const f = frame(), pitch = deep.pitch * f.w, size = pitch * .72
  ink.save(); ink.globalAlpha = deep.show; ink.shadowColor = '#000'; ink.shadowBlur = 5
  deep.bits.forEach((bits, r) => {
    const y = f.top + (deep.y + r * deep.row) * f.h
    let x = f.left + deep.x * f.w - pitch / 2
    ink.textAlign = 'left'; ink.font = `600 ${pitch * .52}px system-ui, sans-serif`
    for (const [text, kind] of deep.words[r]) { ink.fillStyle = INKS[kind]; ink.fillText(text, x, y - pitch * .72); x += ink.measureText(text).width + pitch * .8 }
    ink.textAlign = 'center'; ink.font = `650 ${size}px ui-monospace, Menlo, monospace`
    for (let i = 0; i < 32; i++) {
      const cx = f.left + (deep.x + i * deep.pitch + (i >> 3) * deep.gap) * f.w, number = deep.numbers[r][i]
      if (number >= 0) cells.push({ x: cx, y, half: pitch / 2, number })
      if (number >= 0 && number === over && deep.ready) { ink.strokeStyle = '#fff'; ink.strokeRect(cx - pitch * .45, y - pitch * .5, pitch * .9, pitch) }
      ink.fillStyle = bits[i] === '1' ? '#fff' : INKS[deep.kinds[r][i]]; ink.globalAlpha = deep.show * (bits[i] === '1' ? 1 : .55)
      ink.fillText(bits[i], cx, y + size * .35)
    }
    ink.globalAlpha = deep.show
  })
  ink.restore()
}
const cell = e => cells.find(c => Math.abs(e.clientX - c.x) <= c.half && Math.abs(e.clientY - c.y) <= c.half * 1.3)
const touch = wish => send({ ...wish, voice: $('voice').ariaPressed === 'true' })
for (const b of $('touches').querySelectorAll('[data-touch]')) b.onclick = () => touch({ touch: b.dataset.touch })
$('rise').onclick = () => { hush(); send({ rise: true }) }

// ---- the three shapes of the method: one falls from one into the next
let dive = null, dived = ''
const paints = (text, kinds) => {
  const parts = []; let at = 0
  for (const m of text.matchAll(kinds)) {
    parts.push(text.slice(at, m.index)); at = m.index + m[0].length
    const s = document.createElement('span'); s.className = m[1] ? 'c' : m[2] ? 'k' : m[3] ? 'n' : 'f'; s.textContent = m[0]; parts.push(s)
  }
  parts.push(text.slice(at)); return parts
}
function shape(now) {
  const was = !!dive
  dive = now
  if (was !== !!dive) { $('shapes').hidden = !dive; document.body.classList.toggle('dive', !!dive); sides(); arrange() }
  if (!dive) return
  const key = dive.java + dive.gpu
  if (key !== dived) {
    dived = key; light(0)
    $('asjava').querySelector('.lines').replaceChildren(...dive.java.split('\n').map((text, i) => {
      const line = document.createElement('div'); line.dataset.line = i + 1; line.replaceChildren(...paints(text || ' ', KINDS))
      line.onpointerenter = () => light(i + 1); line.onpointerleave = () => light(0)
      return line
    }))
    $('asbytes').querySelector('tbody').replaceChildren(...dive.steps.map(s => {
      const row = document.createElement('tr'); row.dataset.line = s.line
      row.replaceChildren(...[s.at, s.code, s.what].map(text => { const td = document.createElement('td'); td.textContent = text; return td }))
      row.onpointerenter = () => light(s.line); row.onpointerleave = () => light(0)
      return row
    }))
    $('asgpu').querySelector('pre').replaceChildren(...paints(dive.gpu, /(\/\/[^\n]*)|\b(kernel|void|int|uint|float|bool|if|else|return|device|constant)\b|(\b\d+\.?\d*f?\b)|(\b[a-zA-Z_]\w*(?=\s*\())/g))
    for (const id of ['asjava', 'asbytes', 'asgpu']) { // each one fits, however long the method is
      const s = $(id), body = s.lastElementChild; body.style.fontSize = ''
      const size = parseFloat(getComputedStyle(body).fontSize), room = innerHeight - 330
      const by = Math.min(1, room / Math.max(1, body.scrollHeight), innerWidth * (id === 'asjava' ? .4 : .5) / Math.max(1, body.scrollWidth))
      body.style.fontSize = `${Math.max(9, size * by)}px`
    }
  }
  const d = dive.depth, ease = x => { const p = Math.max(0, Math.min(1, x)); return p * p * (3 - 2 * p) }
  /** One comes from far away, stays, and flies past. */
  const fly = (id, level, stays) => {
    const s = $(id).style, near = ease((d - level + 1) * 1.25 - .25), past = stays ? 0 : ease((d - level) * 1.6)
    s.opacity = near * near * (1 - past); s.visibility = s.opacity > .01 ? '' : 'hidden'
    s.setProperty('--size', (.12 + .88 * near) * (1 + 2.6 * past * past))
  }
  fly('asjava', 1, true); fly('asbytes', 2, false); fly('asgpu', 3, true)
  $('asjava').style.setProperty('--aside', ease(d - 1))
  for (const b of $('views').children) { b.disabled = !dive.ready && b.id !== 'up' || b.dataset.shape === '3' && !dive.gpu; if (b.dataset.shape) b.ariaPressed = Math.round(d) === +b.dataset.shape }
}
const light = line => { for (const e of $('shapes').querySelectorAll('[data-line]')) e.classList.toggle('lit', +e.dataset.line === line) }
for (const b of $('views').querySelectorAll('[data-shape]')) b.onclick = () => send({ shape: +b.dataset.shape })
$('up').onclick = () => { hush(); send({ rise: true }) }

// ---- hands in front of the camera. The pictures go to Java on this computer, and nowhere else
const camera = $('camera'), film = document.createElement('canvas'), lens = film.getContext('2d', { willReadFrequently: true })
let eyes = null, held = 0, alone = 0, lit = 0 // since when nobody shows a hand
async function watch() {
  if (eyes) { blind(); return }
  if (!navigator.mediaDevices?.getUserMedia) { say('This browser gives no camera to this page.'); return }
  const mine = eyes = { stream: null, socket: null }
  $('hands').ariaPressed = true; put('hands', 'Hands on')
  try { mine.stream = await navigator.mediaDevices.getUserMedia({ video: { width: { ideal: 640 }, height: { ideal: 360 }, frameRate: { ideal: 30 } }, audio: false }) }
  catch (e) { if (eyes === mine) blind(e.name === 'NotAllowedError' ? 'Without the camera, your hands cannot be seen. The browser can allow it for this page.' : e.name === 'NotFoundError' ? 'There is no camera.' : `The camera does not start: ${e.message}`); return }
  if (eyes !== mine) { for (const t of mine.stream.getTracks()) t.stop(); return }
  mine.stream.getVideoTracks()[0].onended = () => { if (eyes === mine) blind('The camera is gone.') }
  camera.srcObject = mine.stream; await camera.play().catch(() => {})
  if (box && !spot) { box = false; arrange() }
  $('mirror').hidden = false; document.body.classList.add('hands'); put('seen', 'Getting ready')
  const s = mine.socket = new WebSocket(`ws://${location.host}/hands`)
  s.onopen = () => s.send($('voice').ariaPressed === 'true' ? 'voice' : 'quiet')
  s.onmessage = e => {
    if (eyes !== mine) return
    const news = JSON.parse(e.data)
    if (news.soon) say(news.soon); else if (news.broken) blind(news.broken); else { if (news.ready) { say(''); alone = performance.now() } else follow(news); glance(mine) }
  }
  s.onclose = () => { if (eyes === mine) blind('The hands were let go.') }
}
function blind(why = '') {
  const { stream, socket } = eyes; eyes = null
  for (const t of stream?.getTracks() ?? []) t.stop()
  socket?.close(); camera.srcObject = null; $('mirror').hidden = true; document.body.classList.remove('hands')
  $('hands').ariaPressed = false; put('hands', 'Use hands'); say(why)
}
/** Sends the next picture of the camera, as in a mirror. Only one is on its way at a time. */
function glance(mine) {
  const go = () => {
    if (eyes !== mine || mine.socket.readyState !== WebSocket.OPEN) return
    if (!camera.videoWidth) { setTimeout(go, 50); return }
    const w = 640, h = Math.min(1280, Math.round(w * camera.videoHeight / camera.videoWidth))
    if (film.width !== w || film.height !== h) { film.width = w; film.height = h }
    lens.setTransform(-1, 0, 0, 1, w, 0); lens.drawImage(camera, 0, 0, w, h)
    const from = lens.getImageData(0, 0, w, h).data, to = new Uint8Array(4 + 3 * w * h)
    to[0] = w >> 8; to[1] = w; to[2] = h >> 8; to[3] = h
    for (let i = 0, j = 4; i < from.length; i += 4) { to[j++] = from[i]; to[j++] = from[i + 1]; to[j++] = from[i + 2] }
    mine.socket.send(to)
  }
  document.hidden || !camera.requestVideoFrameCallback ? setTimeout(go, 33) : camera.requestVideoFrameCallback(go)
}
function follow(news) {
  const now = performance.now()
  if (news.hands && !editing) {
    alone = touched = now
    wanted.yaw += news.yaw; wanted.pitch = Math.max(-1.45, Math.min(1.45, wanted.pitch + news.pitch)); wanted.zoom = Math.max(0.12, Math.min(3, wanted.zoom * news.zoom))
  }
  if (news.found) { found(news.found); held = Infinity } else if (!news.pinch && held === Infinity) held = now
  if (held && now - held > 3000) { held = 0; found(null) }
  if (news.did) { lit = now; $('mirror').classList.toggle('fist', news.did === 'collected') }
  if (now - lit > 1500) $('mirror').classList.remove('fist')
  put('seen', now - lit < 1500 && news.did !== undefined && lit ? $('mirror').classList.contains('fist') ? 'Fist: collect the garbage' : 'Not now' : news.hands === 0 ? now - alone > 3000 ? 'Hold a hand up, about an arm away' : 'No hand' : news.pinch ? deep ? 'Pinch: turn a bit over' : 'Pinch: hold a star' : news.hands === 1 ? 'One hand: turn' : 'Two hands: come closer')
}
$('hands').onclick = watch

let pair = false, shown = null, classes = 0, grew = 0
/** The numbers of a moment, when it is over. */
function numbers(result) {
  const key = result && JSON.stringify(result)
  if (key === shown) return
  shown = key
  $('result').hidden = !result
  if (!result) return
  found(null)
  $('title').textContent = result.title; $('note').textContent = result.note; $('note').hidden = !result.note
  $('rows').replaceChildren(...result.rows.map(row => { const tr = document.createElement('tr'); for (const text of row) { const td = document.createElement('td'); td.textContent = text; tr.append(td) } return tr }))
}
/** The next story, under the numbers of the last one. */
const NAMES = ['', 'One core', 'All cores', 'The GPU']
function onward(result) {
  const next = result && told > 0 && told < 3 ? told + 1 : 0
  $('onward').hidden = !next
  if (next) { $('onward').dataset.tour = next; put('onward', `Next story: ${NAMES[next].toLowerCase().replace('gpu', 'GPU')}`) }
}

const narrator = new Audio()
let saying = ''
/** What the program in the jar writes. */
function output(lines) {
  $('output').hidden = !jar || !lines.length
  put('output', lines.join('\n'))
}
/** What the watched JVM runs with, in its own words. */
let known = ''
function setup(rows) {
  const key = JSON.stringify(rows)
  if (key === known) return
  known = key; $('setup').hidden = !rows.length
  $('setup').querySelector('dl').replaceChildren(...rows.flatMap(([a, b]) => ['dt', 'dd'].map((kind, i) => { const e = document.createElement(kind); e.textContent = i ? b : a; return e })))
}
let later = 0, after = null
const hush = () => { clearTimeout(later); after = null; narrator.pause() }
narrator.addEventListener('ended', () => { if (after) after() })
function speak(key) {
  if (key === saying) return
  saying = key
  if (!key) return // she finishes her sentence
  clearTimeout(later); after = null
  const begin = () => {
    hush()
    if ($('voice').ariaPressed !== 'true') return
    narrator.src = `/voice/${key}`
    narrator.play().catch(e => { if (e.name === 'NotAllowedError') say('Your browser blocked the voice. Allow sound for this page.') })
  }
  const left = narrator.paused || narrator.ended ? 0 : (narrator.duration || 8) - narrator.currentTime
  if (left > 0) { after = begin; later = setTimeout(begin, (left + 5) * 1000) } // a line that began late may end
  else begin()
}

function busy(load, faster) {
  const one = (id, name, percent) => {
    const p = $(id); p.style.setProperty('--busy', `${Math.max(0, percent)}%`)
    const [value, label] = [p.children[0], p.children[1]], text = percent < 0 ? 'no reading' : `${percent}% busy`
    if (value.textContent !== text) value.textContent = text
    if (label.textContent !== name) label.textContent = name
  }
  one('cpu', /cpu/i.test(load.cpuName) ? `${load.cpuName}, ${load.cores} cores` : `CPU: ${load.cpuName}, ${load.cores} cores`, load.cpu)
  one('gpu', /gpu/i.test(load.gpuName) ? load.gpuName : `GPU: ${load.gpuName}`, load.gpu)
  put('speech', /^Down/.test(faster) ? faster.replace(/.*?: (.*) MB.*/, 'fetches a voice, $1 MB') : faster ? `the voice, ${faster.replace('× faster than she speaks', '× real time')}` : 'the narrator, on the CPU')
}
const put = (id, words) => { const text = words || ''; if ($(id).textContent !== text) $(id).textContent = text }

/** Where a place of the picture is on the page. */
function frame() {
  const scale = Math.max(innerWidth / sky.width, innerHeight / sky.height), w = sky.width * scale, h = sky.height * scale
  return { left: (innerWidth - w) / 2, top: (innerHeight - h) / 2, w, h }
}

function label(labels) {
  const dots = devicePixelRatio || 1
  if (names.width !== Math.round(innerWidth * dots)) names.width = Math.round(innerWidth * dots)
  if (names.height !== Math.round(innerHeight * dots)) names.height = Math.round(innerHeight * dots)
  ink.setTransform(dots, 0, 0, dots, 0, 0); ink.clearRect(0, 0, innerWidth, innerHeight)
  ink.shadowColor = '#000'; ink.shadowBlur = 6
  const taken = [] // no names under the boxes
  for (const id of ['time', 'panel', 'result', 'found', 'tech', 'side', 'caption', 'ways']) { const r = $(id).getBoundingClientRect(); if (r.width) taken.push({ x: r.x, y: r.y, w: r.width, h: r.height }) }
  write(ink, frame(), innerWidth, 1, labels, taken)
}

/** The names on the picture. @param size of the letters */
function write(ink, f, width, size, labels, taken) {
  const free = (x, y, w, h) => !taken.some(t => x < t.x + t.w + 6 && t.x < x + w + 6 && y < t.y + t.h && t.y < y + h) && taken.push({ x, y, w, h })
  for (const l of labels) { // the important ones come first, and nobody writes over them
    let px = f.left + l.x * f.w
    const py = f.top + l.y * f.h
    if (l.kind === 'place') { // under its place, with what it does now
      ink.textAlign = 'center'; ink.font = `600 ${15 * size}px system-ui, sans-serif`
      let w = ink.measureText(l.text).width
      ink.font = `${13 * size}px system-ui, sans-serif`; w = Math.max(w, ink.measureText(l.about).width)
      if (px > 0 && px < width) px = Math.max(w / 2 + 10, Math.min(width - w / 2 - 10, px)) // whole words at the edges
      if (!free(px - w / 2, py, w, 36 * size)) continue
      ink.fillStyle = '#b4c1d3'; ink.fillText(l.about, px, py + 31 * size)
      ink.font = `600 ${15 * size}px system-ui, sans-serif`; ink.fillStyle = '#fff'; ink.fillText(l.text, px, py + 14 * size)
      continue
    }
    ink.textAlign = 'left'; ink.font = l.kind === 'famous' ? `${12 * size}px system-ui, sans-serif` : `600 ${16 * size}px system-ui, sans-serif`
    const mine = l.kind === 'mine', x = px + (mine ? 20 : 8), y = py + (mine ? -16 : 4)
    if (!free(x, y - 13, ink.measureText(l.text).width, 17)) continue
    ink.fillStyle = l.kind === 'famous' ? '#8f9db1' : '#fff'; ink.fillText(l.text, x, y)
  }
}

function hear(news) {
  if (news.programs) { list(news.programs); return }
  if (news.picked) { found(news.found); return }
  if (news.text && !code.value) { code.value = news.text; paint() }
  if (!news.ready) {
    if (news.problem) say('The universe did not start: ' + news.problem)
    else { say('Preparing the GPU'); setTimeout(ask, 300) }
    return
  }
  if (!started) { started = true; say('') }
  if (news.soon !== null) say(news.soon)
  if (news.ran) { if (going) guest(going); going = ''; hush(); editing = false; told = 0; saying = ''; if (!news.soon) say(''); wanted.zoom = 1; found(null); $('run').disabled = $('open').disabled = $('start').disabled = false; document.activeElement?.blur() }
  if (news.broken) { going = ''; for (const b of $('list').querySelectorAll('button')) b.disabled = false; say(news.broken); $('run').disabled = $('open').disabled = $('start').disabled = false }
}

function say(text) { put('said', text) }
function arrange() {
  $('panel').hidden = !editing && !box || !!dive; $('edit').hidden = !!dive; $('panel').classList.toggle('box', !editing)
  document.body.classList.toggle('beside', !editing && box && !spot && !dive)
  $('edit').ariaPressed = box; put('edit', pair ? 'Try it yourself' : deep ? 'Object' : visiting ? 'Program' : jar ? 'Jar' : 'Method'); $('time').hidden = !running || editing; $('ways').hidden = editing; $('side').hidden = !running || editing || !!deep || !!dive || pair
  $('tech').hidden = !$('found').hidden
  if (editing) $('result').hidden = true; else if (shown) $('result').hidden = false
  $('caption').hidden = editing
  document.body.classList.toggle('numbers', !$('result').hidden)
  document.body.classList.toggle('editing', editing)
  wanted.side = 0
}
/** @param which story, or 0 */
const run = which => {
  if (socket.readyState !== WebSocket.OPEN) return
  $('run').disabled = !which; say(''); hush()
  send({ run: code.value, tour: which, voice: $('voice').ariaPressed === 'true' })
}
$('run').onclick = () => run(0)
for (const b of $('tours').querySelectorAll('button')) b.onclick = () => run(+b.dataset.tour)
$('onward').onclick = () => run(+$('onward').dataset.tour)
$('edit').onclick = () => { box = !box; arrange(); if (box) { place(); code.focus() } }

// a jar that somebody throws: the page keeps it, and runs it only when somebody says so
let jar = null
async function thrown(file) {
  if (!file) return
  say(`Catching ${file.name}`); box = true; arrange()
  try {
    const answer = await fetch('/jar', { method: 'POST', body: file, headers: { 'X-Name': encodeURIComponent(file.name), 'Content-Type': 'application/java-archive' } })
    if (!answer.ok) throw new Error(answer.status === 413 ? `${file.name} is too large, more than 300 MB` : `${file.name} did not arrive`)
    const what = await answer.json()
    if (what.broken) throw new Error(what.broken)
    say(''); holds(what)
  } catch (e) { say(e.message) }
}
let visiting = '', listing = false, going = ''
/** Which of the four sides the box shows: a method, a jar, the programs that run, or the one that we look into. */
function sides() {
  const side = pair ? 'pair' : deep && !visiting ? 'object' : listing ? 'programs' : visiting ? 'guest' : jar ? 'jar' : 'mine'
  for (const id of ['mine', 'jar', 'programs', 'guest', 'object', 'pair']) $(id).hidden = id !== side
  $('intro').hidden = side !== 'mine'; $('moments').hidden = !!jar && !visiting || !!deep || !!dive || pair; $('pairs').hidden = !pair; $('views').hidden = !dive; $('touches').hidden = !deep; $('theirs').hidden = !jar || !!visiting
  for (const b of $('moments').children) b.hidden = (b.dataset.moment === 'p') !== !!visiting
  put('holds', { mine: 'Your method', jar: 'Your jar', programs: 'Programs', guest: 'The program', object: 'One object', pair: 'Two JVMs' }[side])
  $('panel').ariaLabel = $('holds').textContent
}
function guest(name) {
  if (name === visiting || going && name !== going) return
  visiting = name; if (name) listing = false
  put('host', name); sides(); place()
}
/** The programs that one could look into. */
function list(programs) {
  listing = true; sides(); say(programs.length ? '' : 'No other Java program runs here now. Start one, and look again.')
  $('list').replaceChildren(...programs.map(p => {
    const li = document.createElement('li'), b = document.createElement('button'), name = document.createElement('b'), about = document.createElement('span')
    name.textContent = p.name; about.textContent = `${p.since ? `runs for ${p.since}, ` : ''}process ${p.pid}`; b.append(name, about); li.append(b)
    b.onclick = () => { for (const o of $('list').querySelectorAll('button')) o.disabled = true; hush(); jar = null; going = p.name; say('Going in'); send({ visit: p.pid, voice: $('voice').ariaPressed === 'true' }) }
    return li
  }))
  place()
}
$('visit').onclick = $('refresh').onclick = () => { say('Looking for Java programs'); send({ programs: true }) }
for (const b of document.querySelectorAll('[data-twins]')) b.onclick = () => { hush(); say('Two JVMs get ready'); send({ twins: true, voice: $('voice').ariaPressed === 'true' }) }
$('single').onclick = () => { hush(); send({ leave: true }); pair = false; document.body.classList.remove('pair'); editing = box = true; found(null); say(''); sides(); place(); arrange() }
$('home').onclick = () => { listing = false; say(''); sides(); place() }
$('leave').onclick = () => { hush(); send({ leave: true }); visiting = ''; editing = box = true; found(null); say(''); sides(); place(); arrange() }

function holds(what) {
  jar = what
  listing = false; sides()
  if (jar) {
    put('jarname', jar.name)
    put('jarabout', `${jar.classes.toLocaleString('en')} classes, ${(jar.bytes / 1e6).toFixed(1)} MB. ${jar.main ? `Main class: ${jar.main}` : 'A library, without a main class.'}`)
    $('start').hidden = $('with').hidden = !jar.main
    put('care', jar.main ? 'To look inside loads its classes and runs none of its code. To run it starts the program on this computer, with your rights, so do that only with a jar that you trust.' : 'To look inside loads its classes and runs none of its code.')
  }
  place(); arrange()
}
const launch = how => { hush(); $('open').disabled = $('start').disabled = true; say(''); send({ jar: how, arguments: $('arguments').value }) }
$('open').onclick = () => launch('look')
$('start').onclick = () => launch('run')
$('arguments').addEventListener('keydown', e => { if (e.key === 'Enter' && !e.metaKey && !e.ctrlKey) launch('run') })
$('pick').onclick = () => $('file').click()
$('file').onchange = () => { thrown($('file').files[0]); $('file').value = '' }
$('back').onclick = () => { say(''); holds(null) }
const files = e => [...(e.dataTransfer?.types || [])].includes('Files')
addEventListener('dragover', e => { if (files(e)) { e.preventDefault(); $('catch').hidden = false } })
addEventListener('dragleave', e => { if (!e.relatedTarget) $('catch').hidden = true })
addEventListener('drop', e => { if (files(e)) { e.preventDefault(); $('catch').hidden = true; thrown(e.dataTransfer.files[0]) } })

$('hide').onclick = () => { box = false; arrange(); $('edit').focus() }
$('voice').onclick = () => {
  const on = $('voice').ariaPressed !== 'true'
  $('voice').ariaPressed = on; put('voice', on ? 'Voice on' : 'Voice off')
  if (!on) hush()
}

// ---- music, made by the server. Browsers only allow it after a first click
let hall = null, volume = null, band = null, piece = null
async function tune() {
  if (!hall) return
  const on = $('music').ariaPressed === 'true'
  if (!on) { if (band) { const old = band; band = null; old.gain.gain.setTargetAtTime(0, hall.currentTime, .6); setTimeout(() => old.source.stop(), 4000) } return }
  if (band) return
  try { piece ||= fetch('/music.wav').then(r => { if (!r.ok) throw new Error('no music'); return r.arrayBuffer() }).then(b => hall.decodeAudioData(b)); await piece } catch { piece = null; return }
  if (band || $('music').ariaPressed !== 'true') return
  const source = hall.createBufferSource(), gain = hall.createGain()
  source.buffer = await piece; source.loop = true
  gain.gain.value = 0; gain.gain.setTargetAtTime(1, hall.currentTime, 2)
  source.connect(gain).connect(volume); source.start(); band = { source, gain }
}
/** While the narrator speaks, the music steps back. */
const softer = on => volume?.gain.setTargetAtTime(on ? .2 : .42, hall.currentTime, on ? .5 : 1.4)
narrator.addEventListener('playing', () => softer(true))
for (const end of ['pause', 'ended', 'emptied']) narrator.addEventListener(end, () => softer(false))
function wake() {
  if (!started) return
  if (!hall) { hall = new AudioContext(); volume = hall.createGain(); volume.gain.value = narrator.paused ? .42 : .2; volume.connect(hall.destination) }
  if (hall.state === 'suspended') hall.resume()
  tune()
}
for (const kind of ['pointerup', 'keydown']) document.addEventListener(kind, wake)
$('music').onclick = () => { const on = $('music').ariaPressed !== 'true'; $('music').ariaPressed = on; put('music', on ? 'Music on' : 'Music off'); tune() }

// the box with the method goes where somebody puts it
let spot = null, grabbed = null
function place() {
  const p = $('panel')
  if (editing || !spot) { p.style.cssText = ''; return }
  spot = { x: Math.max(4, Math.min(innerWidth - p.offsetWidth - 4, spot.x)), y: Math.max(4, Math.min(innerHeight - p.offsetHeight - 4, spot.y)) }
  p.style.cssText = `left:${spot.x}px;top:${spot.y}px;right:auto;bottom:auto`
}
const grab = $('move')
grab.addEventListener('pointerdown', e => { const r = $('panel').getBoundingClientRect(); grabbed = { x: e.clientX - r.x, y: e.clientY - r.y }; grab.setPointerCapture(e.pointerId) })
grab.addEventListener('pointermove', e => { if (grabbed) { spot = { x: e.clientX - grabbed.x, y: e.clientY - grabbed.y }; place(); arrange() } })
for (const end of ['pointerup', 'pointercancel']) grab.addEventListener(end, () => { grabbed = null })
grab.addEventListener('dblclick', () => { spot = null; place(); arrange() })
grab.addEventListener('keydown', e => {
  const way = { ArrowLeft: [-24, 0], ArrowRight: [24, 0], ArrowUp: [0, -24], ArrowDown: [0, 24] }[e.key]
  if (!way) return
  e.preventDefault(); const r = $('panel').getBoundingClientRect(); spot = { x: r.x + way[0], y: r.y + way[1] }; place(); arrange()
})
addEventListener('resize', place)
new ResizeObserver(() => document.body.style.setProperty('--floor', `${Math.max(88, $('ways').offsetHeight + 44)}px`)).observe($('ways')) // everything stands above the buttons
$('again').onclick = () => { hush(); wanted.zoom = 1; found(null); send({ again: true }) }
$('skip').onclick = () => { hush(); send({ skip: true }) }
for (const b of $('moments').children) b.onclick = () => { wanted.zoom = 1; found(null); touched = -1e9; send({ close: true }); send({ moment: b.dataset.moment, voice: $('voice').ariaPressed === 'true' }) }
$('done').onclick = () => send({ close: true })
$('close').onclick = () => found(null)

function found(star) {
  $('found').hidden = !star
  if (star && shown) send({ close: true })
  if (!star) return
  $('what').textContent = star.name.replace('::', '.')
  $('which').textContent = `${star.what}, first seen after ${(star.at / 1e6).toFixed(3)} milliseconds`
  $('lines').textContent = star.lines.join('\n')
}

const KINDS = /(\/\*[\s\S]*?\*\/|\/\/[^\n]*)|\b(float|int|boolean|return|if|else)\b|(\b\d+\.?\d*f?\b)|(\b[a-zA-Z_]\w*(?=\s*\())/g
function paint() {
  $('colors').replaceChildren(...paints(code.value, KINDS), '\n')
}
code.addEventListener('input', paint)
addEventListener('keydown', e => {
  if ((e.metaKey || e.ctrlKey) && e.key === 'Enter' && (editing || box) && !jar && !deep && !pair) { e.preventDefault(); run(0) }
  if (e.key === 'Escape') { if (!$('found').hidden) found(null); else if (deep || dive) $('rise').click(); else if (running) { box = false; arrange() } }
})

const fingers = new Map()
sky.addEventListener('pointerdown', e => { sky.setPointerCapture(e.pointerId); fingers.set(e.pointerId, { x: e.clientX, y: e.clientY, from: e }); moved = false; document.activeElement?.blur() })
sky.addEventListener('pointermove', e => {
  const before = fingers.get(e.pointerId)
  if (deep) { over = cell(e)?.number ?? -1; sky.style.cursor = over >= 0 && deep.ready ? 'pointer' : '' }
  if (!before) return
  if (Math.hypot(e.clientX - before.from.clientX, e.clientY - before.from.clientY) > 4) moved = true
  touched = performance.now()
  if (fingers.size === 1) {
    wanted.yaw -= (e.clientX - before.x) * 0.005
    wanted.pitch = Math.max(-1.45, Math.min(1.45, wanted.pitch + (e.clientY - before.y) * 0.005))
  } else {
    const other = [...fingers].find(([id]) => id !== e.pointerId)[1], apart = (x, y) => Math.hypot(x - other.x, y - other.y)
    zoom(apart(before.x, before.y) / Math.max(1, apart(e.clientX, e.clientY)))
  }
  before.x = e.clientX; before.y = e.clientY
})
sky.addEventListener('pointerup', e => {
  if (deep) { const c = cell(e); if (c && deep.ready && !moved) touch({ bit: c.number }) }
  else if (fingers.size === 1 && !moved && running && !editing) { const f = frame(); touched = performance.now(); send({ pick: [(e.clientX - f.left) / f.w, (e.clientY - f.top) / f.h] }) }
  fingers.delete(e.pointerId)
})
sky.addEventListener('pointercancel', e => fingers.delete(e.pointerId))
const zoom = by => { wanted.zoom = Math.max(0.12, Math.min(3, wanted.zoom * by)); touched = performance.now() }
sky.addEventListener('wheel', e => { e.preventDefault(); zoom(Math.exp(Math.max(-60, Math.min(60, e.deltaY)) * 0.002)) }, { passive: false })

connect()
