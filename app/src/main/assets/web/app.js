(() => {
  'use strict';
  const $ = (id) => document.getElementById(id);
  const sessionId = (() => {
    try {
      let value = localStorage.getItem('jarvis-session-id');
      if (!value) {
        value = (crypto.randomUUID ? crypto.randomUUID() : 'j' + Date.now() + Math.random().toString(16).slice(2));
        localStorage.setItem('jarvis-session-id', value);
      }
      return value;
    } catch (_) { return 'jarvis-' + Date.now(); }
  })();
  let autoSpeak = true;
  let generatedFiles = [];
  let generatedProjectName = '';
  let activeFile = '';
  let recognition = null;
  let busy = false;
  let toastTimer = null;
  const palettes = {
    cyan: ['#27d9f3', '39,217,243'],
    blue: ['#5795ff', '87,149,255'],
    violet: ['#a68cff', '166,140,255'],
    green: ['#42dca0', '66,220,160'],
    amber: ['#efb85c', '239,184,92']
  };

  function toast(message) {
    const el = $('toast');
    el.textContent = message;
    el.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.remove('show'), 2800);
  }

  function addFeed(title, detail, kind = 'cyan', stamp = 'NOW') {
    const feed = $('activityFeed');
    if (!feed) return;
    const symbols = { cyan: '⌁', violet: '◈', green: '▦', blue: '⌘', amber: '◉' };
    const item = document.createElement('div');
    item.className = 'feed-item';
    const icon = document.createElement('span');
    icon.className = `feed-icon ${kind}`;
    icon.textContent = symbols[kind] || '⌁';
    const content = document.createElement('div');
    const strong = document.createElement('b');
    strong.textContent = title;
    const small = document.createElement('small');
    small.textContent = detail;
    content.append(strong, small);
    const time = document.createElement('time');
    time.textContent = stamp;
    item.append(icon, content, time);
    feed.prepend(item);
    while (feed.children.length > 6) feed.removeChild(feed.lastElementChild);
  }

  function setCoreState(state) {
    $('coreState').textContent = state.toUpperCase();
    $('voiceStatus').textContent = state.toUpperCase();
    $('orbitStage').classList.toggle('listening', /listen|think|processing/i.test(state));
  }

  function openModal(id) {
    const el = $(id);
    if (!el) return;
    el.classList.add('open');
    el.setAttribute('aria-hidden', 'false');
    document.body.style.overflow = 'hidden';
    if (id === 'chatModal') setTimeout(() => $('chatInput').focus(), 140);
  }
  function closeModal(id) {
    const el = $(id);
    if (!el) return;
    el.classList.remove('open');
    el.setAttribute('aria-hidden', 'true');
    if (!document.querySelector('.modal-layer.open')) document.body.style.overflow = '';
  }

  function applyColor(color, announce = true) {
    const palette = palettes[color];
    if (!palette) return false;
    document.documentElement.style.setProperty('--accent', palette[0]);
    document.documentElement.style.setProperty('--accent-rgb', palette[1]);
    try { localStorage.setItem('jarvis-accent', color); } catch (_) {}
    if (announce) {
      toast(`System colour changed to ${color}.`);
      addFeed('Interface theme updated', `Accent colour: ${color}`, 'violet');
    }
    return true;
  }

  function applyLocalCommand(message) {
    const match = message.match(/(?:turn|change|set)\s+(?:the\s+)?(?:system|interface|jarvis)?\s*(?:colour|color|theme)\s+(?:to\s+)?(cyan|blue|violet|purple|green|amber|orange)/i);
    if (!match) return false;
    let color = match[1].toLowerCase();
    if (color === 'purple') color = 'violet';
    if (color === 'orange') color = 'amber';
    applyColor(color, true);
    addMessage('assistant', `System colour updated to ${color}.`);
    return true;
  }

  function updateClock() {
    const now = new Date();
    $('currentDate').textContent = now.toLocaleDateString(undefined, { weekday: 'long', day: '2-digit', month: 'short', year: 'numeric' }).toUpperCase();
    $('currentTime').textContent = now.toLocaleTimeString(undefined, { hour12: true, hour: '2-digit', minute: '2-digit', second: '2-digit' }).toLowerCase();
  }

  async function requestJSON(url, body) {
    const response = await fetch(url, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body)
    });
    let data;
    try { data = await response.json(); } catch (_) { throw new Error(`Server returned HTTP ${response.status}.`); }
    if (!response.ok || data.error) throw new Error(data.error || `Request failed (${response.status}).`);
    return data;
  }

  async function refreshStatus() {
    try {
      const response = await fetch('/api/status', { cache: 'no-store' });
      const status = await response.json();
      const linked = !!status.gemini_configured;
      $('sideDot').classList.toggle('online', true);
      $('topDot').classList.toggle('online', true);
      $('sideStatusText').textContent = 'SYSTEM ONLINE';
      $('sideGemini').textContent = linked ? 'CONNECTED' : 'SETUP NEEDED';
      $('sideGemini').className = linked ? 'good' : '';
      $('topConnection').textContent = linked ? 'GEMINI CONNECTED' : 'LOCAL · API SETUP';
      $('coreModel').textContent = linked ? String(status.model || 'GEMINI').toUpperCase() : 'API KEY REQUIRED';
      $('coreState').textContent = linked ? 'SYSTEM STANDBY' : 'AWAITING API KEY';
      $('timelineGemini').textContent = linked ? 'CONNECTED' : 'PENDING';
      $('timelineGemini').classList.toggle('pending', !linked);
      $('llmStatus').textContent = linked ? '1 CONNECTED' : 'NOT CONFIGURED';
      $('providerModel').textContent = linked ? status.model : 'Run setup_key.py in Termux';
      $('providerDot').classList.toggle('online', linked);
      $('settingsGeminiState').textContent = linked ? `Connected · ${status.model}` : 'No Gemini API key is configured yet.';
      $('settingsGeminiBadge').textContent = linked ? 'CONNECTED' : 'SETUP NEEDED';
      $('settingsGeminiBadge').style.color = linked ? 'var(--green)' : 'var(--amber)';
      $('projectsFolder').textContent = status.projects_dir || '~/JARVIS_PROJECTS';
      $('footerSystem').textContent = linked ? 'ONLINE' : 'API SETUP REQUIRED';
      $('footerSystem').style.color = linked ? 'var(--green)' : 'var(--amber)';
      const metrics = status.metrics || {};
      setGauge('cpu', metrics.cpu);
      setGauge('ram', metrics.ram);
      setGauge('battery', metrics.battery);
      $('uptimeValue').textContent = metrics.uptime_minutes == null ? 'DEVICE DATA LIMITED' : `${Math.floor(metrics.uptime_minutes / 60)}H ${metrics.uptime_minutes % 60}M UPTIME`;
      if (linked && !window.jarvisGeminiWasReady) {
        addFeed('Gemini connection ready', `Model: ${status.model}`, 'green');
        window.jarvisGeminiWasReady = true;
      }
      if (!linked) window.jarvisGeminiWasReady = false;
      $('chatModelLabel').textContent = String(status.model || 'GEMINI').toUpperCase();
      $('chatModelLabel').style.color = linked ? 'var(--accent)' : 'var(--amber)';
      return status;
    } catch (error) {
      $('sideStatusText').textContent = 'LOCAL SERVER ISSUE';
      $('topConnection').textContent = 'SERVER OFFLINE';
      $('footerSystem').textContent = 'SERVER OFFLINE';
      toast('Cannot reach the local Termux server. Is it running?');
      return null;
    }
  }

  function setGauge(name, value) {
    const has = Number.isFinite(value);
    const safe = has ? Math.max(0, Math.min(100, value)) : 0;
    $(`${name}Gauge`).style.setProperty('--value', safe);
    $(`${name}Value`).textContent = has ? `${safe}%` : '--';
  }

  function addMessage(role, text) {
    const container = $('chatMessages');
    const row = document.createElement('div');
    row.className = `message ${role === 'user' ? 'user-message' : 'assistant-message'}`;
    const avatar = document.createElement('span');
    avatar.className = 'message-avatar';
    avatar.textContent = role === 'user' ? 'O' : 'J';
    const body = document.createElement('div');
    const label = document.createElement('small');
    label.textContent = role === 'user' ? 'OPERATOR' : 'JARVIS · GEMINI';
    const paragraph = document.createElement('p');
    paragraph.textContent = text;
    body.append(label, paragraph);
    row.append(avatar, body);
    container.appendChild(row);
    container.scrollTop = container.scrollHeight;
    return row;
  }

  function speak(text) {
    if (!autoSpeak || !('speechSynthesis' in window)) return;
    window.speechSynthesis.cancel();
    const utterance = new SpeechSynthesisUtterance(text.slice(0, 1800));
    utterance.rate = 0.94;
    utterance.pitch = 1.04;
    const voices = window.speechSynthesis.getVoices();
    const preferred = voices.find(v => /female|samantha|zira|google.*english/i.test(v.name));
    if (preferred) utterance.voice = preferred;
    window.speechSynthesis.speak(utterance);
  }

  async function sendChat(message) {
    const trimmed = message.trim();
    if (!trimmed || busy) return;
    $('chatInput').value = '';
    addMessage('user', trimmed);
    if (applyLocalCommand(trimmed)) return;
    busy = true;
    setCoreState('THINKING');
    addFeed('New AI request', trimmed.slice(0, 64), 'cyan');
    const typingRow = document.createElement('div');
    typingRow.className = 'message assistant-message';
    typingRow.innerHTML = '<span class="message-avatar">J</span><div><small>JARVIS · PROCESSING</small><div class="typing-indicator"><i></i><i></i><i></i></div></div>';
    $('chatMessages').appendChild(typingRow);
    $('chatMessages').scrollTop = $('chatMessages').scrollHeight;
    try {
      const result = await requestJSON('/api/chat', { message: trimmed, session_id: sessionId });
      typingRow.remove();
      addMessage('assistant', result.reply);
      speak(result.reply);
      addFeed('Gemini response received', 'AI Core completed the request', 'green');
      $('memoryCount').textContent = '01';
      setCoreState('SYSTEM STANDBY');
    } catch (error) {
      typingRow.remove();
      addMessage('assistant', `I couldn't complete that request. ${error.message}`);
      addFeed('AI request needs attention', error.message.slice(0, 64), 'amber');
      setCoreState('SYSTEM STANDBY');
    } finally {
      busy = false;
    }
  }

  function setupSpeech() {
    const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition;
    if (!SpeechRecognition) {
      toast('Voice recognition is not available in this browser. Use the text field instead.');
      return null;
    }
    recognition = new SpeechRecognition();
    recognition.lang = navigator.language || 'en-IN';
    recognition.interimResults = false;
    recognition.maxAlternatives = 1;
    recognition.onstart = () => { setCoreState('LISTENING'); $('voiceStatus').textContent = 'LISTENING'; };
    recognition.onresult = (event) => {
      const text = event.results?.[0]?.[0]?.transcript || '';
      if (text) sendChat(text);
    };
    recognition.onerror = (event) => {
      setCoreState('SYSTEM STANDBY');
      toast(event.error === 'not-allowed' ? 'Microphone permission was denied.' : 'Voice input stopped. Try again or type a message.');
    };
    recognition.onend = () => setCoreState('SYSTEM STANDBY');
    return recognition;
  }

  function startListening() {
    const engine = recognition || setupSpeech();
    if (!engine) return;
    try { engine.start(); } catch (_) { toast('Voice input is already active.'); }
  }

  function openChat() { openModal('chatModal'); }
  function openBuilder() { openModal('builderModal'); }

  async function generateProject(event) {
    event.preventDefault();
    const idea = $('appIdea').value.trim();
    if (idea.length < 8) { toast('Describe your app idea first.'); return; }
    const button = $('buildButton');
    button.disabled = true;
    button.textContent = 'GENERATING…';
    $('builderResult').hidden = true;
    setCoreState('BUILDING PROJECT');
    addFeed('App Builder started', idea.slice(0, 58), 'violet');
    try {
      const result = await requestJSON('/api/build', { idea });
      generatedFiles = result.files;
      generatedProjectName = result.name;
      $('generatedName').textContent = result.name;
      $('generatedSummary').textContent = result.summary;
      $('builderResult').hidden = false;
      renderFileList();
      addFeed('Project source generated', `${generatedFiles.length} source files ready for review`, 'green');
      toast(`Generated ${generatedFiles.length} project files.`);
    } catch (error) {
      toast(error.message);
      addFeed('App Builder needs attention', error.message.slice(0, 58), 'amber');
    } finally {
      button.disabled = false;
      button.textContent = '✦ GENERATE PROJECT';
      setCoreState('SYSTEM STANDBY');
    }
  }

  function renderFileList() {
    const list = $('fileList');
    list.textContent = '';
    generatedFiles.forEach((file, index) => {
      const button = document.createElement('button');
      button.className = 'file-button' + (index === 0 ? ' active' : '');
      button.textContent = '▤  ' + file.path;
      button.title = file.path;
      button.addEventListener('click', () => selectFile(file.path));
      list.appendChild(button);
    });
    activeFile = generatedFiles[0]?.path || '';
    showFile(activeFile);
  }

  function selectFile(path) {
    activeFile = path;
    document.querySelectorAll('.file-button').forEach(button => button.classList.toggle('active', button.textContent.includes(path)));
    showFile(path);
  }

  function showFile(path) {
    const file = generatedFiles.find(item => item.path === path);
    $('codePreview').textContent = file ? file.content : 'Select a file to preview its source.';
  }

  async function saveProject() {
    if (!generatedFiles.length) return;
    const button = $('saveProjectButton');
    button.disabled = true;
    button.textContent = 'SAVING…';
    try {
      const result = await requestJSON('/api/save-project', { name: generatedProjectName, files: generatedFiles });
      $('saveLocation').textContent = `SAVED: ${result.saved_to}  ·  ZIP: ${result.zip_path}`;
      button.textContent = 'SAVED ✓';
      addFeed('Project saved to Termux', generatedProjectName, 'green');
      toast('Project saved in ~/JARVIS_PROJECTS.');
    } catch (error) {
      button.textContent = 'SAVE TO TERMUX ↧';
      toast(error.message);
    } finally {
      button.disabled = false;
    }
  }

  function setNav(name) {
    document.querySelectorAll('.nav-item').forEach(item => item.classList.toggle('active', item.dataset.nav === name));
    const labels = { dashboard: 'COMMAND CENTRE', chat: 'AI CORE', builder: 'APP BUILDER', agents: 'ACTIVE AGENTS', system: 'SYSTEM MONITOR' };
    $('pageCrumb').textContent = labels[name] || 'COMMAND CENTRE';
    $('sidebar').classList.remove('open');
    if (name === 'chat') openChat();
    else if (name === 'builder') openBuilder();
    else if (name === 'agents') $('agentsPanel').scrollIntoView({ behavior: 'smooth', block: 'center' });
    else if (name === 'system') $('systemPanel').scrollIntoView({ behavior: 'smooth', block: 'center' });
    else window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  function bindEvents() {
    document.querySelectorAll('[data-close]').forEach(button => button.addEventListener('click', () => closeModal(button.dataset.close)));
    document.querySelectorAll('.modal-layer').forEach(layer => layer.addEventListener('click', (event) => { if (event.target === layer) closeModal(layer.id); }));
    document.querySelectorAll('.nav-item').forEach(button => button.addEventListener('click', () => setNav(button.dataset.nav)));
    $('menuButton').addEventListener('click', () => $('sidebar').classList.toggle('open'));
    $('talkButton').addEventListener('click', openChat);
    $('typeButton').addEventListener('click', openChat);
    $('quickChat').addEventListener('click', openChat);
    $('quickBuild').addEventListener('click', openBuilder);
    $('quickSystem').addEventListener('click', () => { $('systemPanel').scrollIntoView({ behavior: 'smooth' }); toast('System monitor opened.'); });
    $('quickTheme').addEventListener('click', () => openModal('settingsModal'));
    $('settingsButton').addEventListener('click', () => openModal('settingsModal'));
    $('manageProviders').addEventListener('click', () => openModal('settingsModal'));
    $('newChatLink').addEventListener('click', async () => {
      try { await requestJSON('/api/reset-chat', { session_id: sessionId }); } catch (_) {}
      $('chatMessages').textContent = '';
      addMessage('assistant', 'New session initialized. JARVIS online.');
      openChat();
      toast('New AI session started.');
    });
    $('resetMemory').addEventListener('click', async () => {
      try { await requestJSON('/api/reset-chat', { session_id: sessionId }); } catch (_) {}
      $('chatMessages').textContent = '';
      addMessage('assistant', 'Session memory cleared. JARVIS online.');
      $('memoryCount').textContent = '00';
      toast('Current chat session reset.');
    });
    $('chatForm').addEventListener('submit', event => { event.preventDefault(); sendChat($('chatInput').value); });
    $('chatMic').addEventListener('click', startListening);
    $('speakToggle').addEventListener('click', () => {
      autoSpeak = !autoSpeak;
      $('speakToggle').classList.toggle('active', autoSpeak);
      $('speakToggle').textContent = autoSpeak ? 'VOICE REPLY ON' : 'VOICE REPLY OFF';
      if (!autoSpeak && 'speechSynthesis' in window) window.speechSynthesis.cancel();
    });
    $('builderForm').addEventListener('submit', generateProject);
    $('saveProjectButton').addEventListener('click', saveProject);
    $('clearFeed').addEventListener('click', () => { $('activityFeed').textContent = ''; toast('Activity feed cleared.'); });
    $('themeButton').addEventListener('click', () => cycleTheme());
    document.querySelectorAll('.color-dot').forEach(button => button.addEventListener('click', () => applyColor(button.dataset.color)));
    $('quickTheme').addEventListener('click', () => openModal('settingsModal'));
    $('sideGemini').addEventListener('click', () => openModal('settingsModal'));
    document.querySelectorAll('.agent-card').forEach(button => button.addEventListener('click', () => {
      const agent = button.dataset.agent;
      if (agent === 'Coding Agent') openBuilder();
      else {
        openChat();
        $('chatInput').value = `JARVIS, activate ${agent} and tell me what it can do.`;
        $('chatInput').focus();
      }
    }));
    $('themeButton').title = 'Cycle system colour';
  }

  function cycleTheme() {
    const names = Object.keys(palettes);
    const current = (() => {
      try { return localStorage.getItem('jarvis-accent') || 'cyan'; } catch (_) { return 'cyan'; }
    })();
    const next = names[(names.indexOf(current) + 1) % names.length];
    applyColor(next);
  }

  function start() {
    try {
      const saved = localStorage.getItem('jarvis-accent');
      if (saved && palettes[saved]) applyColor(saved, false);
    } catch (_) {}
    updateClock();
    setInterval(updateClock, 1000);
    bindEvents();
    refreshStatus();
    setInterval(refreshStatus, 15000);
    if ('speechSynthesis' in window) window.speechSynthesis.getVoices();
    addFeed('Command centre ready', 'Waiting for operator input', 'green');
  }

  document.addEventListener('DOMContentLoaded', start);
})();
