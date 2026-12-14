/* Veloce AI cloud client — no provider keys are stored in the app. */
(function () {
  const KEY = 'veloce_cloud_url';
  const getBase = () => (localStorage.getItem(KEY) || '').trim().replace(/\/+$/, '');
  const log = (level, message) => { try { if (typeof addLog === 'function') addLog(level, message); } catch (_) {} };
  window.ensurePuterSession = async function () {
    let base = getBase();
    if (!base) {
      base = (window.prompt('Cole a URL HTTPS do servidor Veloce AI (ex.: https://seu-app.onrender.com):') || '').trim();
      if (!base) throw new Error('Servidor não configurado. Toque em Conectar e informe a URL do servidor.');
      base = base.replace(/\/+$/, '');
      localStorage.setItem(KEY, base);
    }
    return true;
  };
  window.connectPuter = async function () {
    const current = getBase();
    const value = window.prompt('URL HTTPS do servidor Veloce AI:', current || 'https://');
    if (value === null) return;
    const base = value.trim().replace(/\/+$/, '');
    if (!/^https:\/\//i.test(base)) { if (typeof showToast === 'function') showToast('Informe uma URL HTTPS válida.', null); return; }
    localStorage.setItem(KEY, base);
    const button = document.getElementById('puter-connect-btn');
    if (button) button.textContent = 'Verificando...';
    try {
      const r = await fetch(base + '/health', {headers:{'Accept':'application/json'}});
      if (!r.ok) throw new Error('Servidor respondeu HTTP ' + r.status);
      const data = await r.json();
      if (button) button.textContent = data.model_configured ? '● Servidor conectado' : '⚠ Servidor sem modelo';
      const status = document.getElementById('engine-status');
      if (status) status.textContent = data.model_configured ? 'Servidor conectado' : 'Servidor ativo, IA não configurada';
      if (typeof showToast === 'function') showToast(data.model_configured ? 'Servidor conectado.' : 'Servidor ativo, mas falta configurar o provedor de IA.', null);
      log(data.model_configured ? 'INFO' : 'WARN', 'Health check: ' + base);
    } catch (e) {
      if (button) button.textContent = '○ Conectar';
      if (typeof showToast === 'function') showToast('Não consegui acessar o servidor: ' + e.message, null);
      log('ERROR', e.message);
    }
  };
  window.updateConnectionBadge = function () {
    const b = document.getElementById('puter-connect-btn');
    if (b) b.textContent = getBase() ? '● Servidor salvo' : '○ Conectar';
  };
  window.generateChatText = async function (userText, fileContext) {
    const base = getBase();
    if (!base) throw new Error('Conecte primeiro seu servidor Veloce AI.');
    const chat = typeof getCurrentChat === 'function' ? getCurrentChat() : null;
    const history = (chat?.messages || []).filter(m => m.role === 'user' || m.role === 'assistant').slice(0, -2).slice(-12)
      .filter(m => m.text).map(m => ({role:m.role === 'assistant' ? 'assistant' : 'user', content:String(m.text).slice(0,12000)}));
    const message = (userText || 'Analise os arquivos enviados.') + (fileContext ? '\n\nConteúdo dos arquivos:\n' + fileContext : '');
    const response = await fetch(base + '/api/chat', {
      method:'POST', headers:{'Content-Type':'application/json','Accept':'application/json'},
      body:JSON.stringify({message,history})
    });
    let data = {};
    try { data = await response.json(); } catch (_) {}
    if (!response.ok) throw new Error(data.detail || ('Erro do servidor: HTTP ' + response.status));
    if (!data.answer) throw new Error('O servidor não retornou uma resposta.');
    return data.answer;
  };
  window.generateStructuredSlides = async function (topic, fileContext, count) {
    const prompt = 'Crie uma apresentação profissional com exatamente ' + count + ' slides sobre: ' + topic +
      '\n' + (fileContext || '') +
      '\nRetorne somente JSON válido, um array de objetos com title, subtitle, bullets (array) e notes.';
    const raw = await window.generateChatText(prompt, '');
    const cleaned = raw.replace(/```json|\`\`\`/gi, '').trim();
    const start = cleaned.indexOf('['), end = cleaned.lastIndexOf(']');
    if (start < 0 || end < start) throw new Error('O modelo não retornou os slides em JSON. Tente novamente.');
    const slides = JSON.parse(cleaned.slice(start, end + 1));
    if (!Array.isArray(slides) || !slides.length) throw new Error('A apresentação veio vazia.');
    return slides;
  };
  window.generateNanoBananaImage = async function () {
    throw new Error('Geração de imagens ainda não está conectada ao servidor. Esta função não vai fingir que criou uma imagem.');
  };
  window.generateEditedPhoto = async function () {
    throw new Error('Edição de imagens ainda não está conectada ao servidor.');
  };
  window.handleAnimateOrVideo = async function () {
    throw new Error('Geração de vídeo ainda não está conectada ao servidor.');
  };
  window.addEventListener('DOMContentLoaded', function () {
    const badge = document.getElementById('puter-connect-btn');
    if (badge) badge.textContent = getBase() ? '● Servidor salvo' : '○ Conectar';
    const hint = document.getElementById('engine-status');
    if (hint) hint.textContent = getBase() ? 'Servidor configurado' : 'Conecte o servidor cloud';
  });
})();