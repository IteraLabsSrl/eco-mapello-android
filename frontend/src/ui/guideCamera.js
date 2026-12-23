import { classifyFrame, hasCameraModel } from '../services/guideCamera.js';
import { createIconHTML } from '../utils.js';

const labels = {
  it: {
    title:'Cerca con la fotocamera', start:'Attiva fotocamera', capture:'Riconosci oggetto',
    privacy:'L’IA del browser analizza un solo fotogramma sul dispositivo. L’app non salva né invia immagini.',
    warning:'L’IA può sbagliare. Verifica sempre l’oggetto, il materiale e le condizioni.',
    preview:'Inquadra un solo oggetto, senza persone o dati personali.',
    waiting:'Attendo la fotocamera…', busy:'Riconoscimento sul dispositivo…',
    denied:'Accesso negato. Per riprovare, consenti la fotocamera nelle impostazioni del sito.',
    unavailable:'Fotocamera non disponibile. Puoi cercare per nome.',
    unknown:'Nessuna corrispondenza sicura. Riprova o cerca per nome.',
    confirm:'È questo l’oggetto?', search:'Cerca', retry:'Riprova', close:'Chiudi',
  },
  en: {
    title:'Search with your camera', start:'Turn on camera', capture:'Identify object',
    privacy:'The browser’s AI analyses a single frame on your device. The app never saves or sends images.',
    warning:'AI can be wrong. Always check the object, material and condition.',
    preview:'Frame just one object. Keep people and personal details out of view.',
    waiting:'Waiting for camera…', busy:'Identifying on this device…',
    denied:'Access denied. Allow the camera in site settings to try again.',
    unavailable:'Camera unavailable. You can still search by name.',
    unknown:'No reliable match. Try again or search by name.',
    confirm:'Is this the object?', search:'Search for', retry:'Try again', close:'Close',
  },
};

const scanLabels = {
  it: {
    title:'Scansiona i codici', capture:'Trascrivi codici', busy:'Leggo i codici sul dispositivo…',
    preview:'Inquadra solo la parte con i codici, senza persone o dati personali.',
    warning:'L’IA può sbagliare o saltare righe. Ricontrolla ogni codice e le avvertenze sull’imballaggio.',
    unknown:'Nessun codice leggibile con certezza. Riprova o trascrivilo a mano.',
    confirm:'Bozza da verificare', edit:'Modifica la bozza',
  },
  en: {
    title:'Scan codes', capture:'Transcribe codes', busy:'Reading codes on this device…',
    preview:'Frame just the codes. Keep people and personal details out of view.',
    warning:'AI may misread codes or miss lines. Check every code and warning on the packaging.',
    unknown:'No clear code. Try again or type the text yourself.',
    confirm:'Draft for review', edit:'Edit draft',
  },
};

function stop(stream) {
  stream?.getTracks().forEach(track => track.stop());
}

async function canOfferCamera() {
  const media = navigator.mediaDevices;
  if (!window.isSecureContext || window.top !== window || !media?.getUserMedia
    || !window.HTMLDialogElement?.prototype.showModal || !(await hasCameraModel())) return false;
  try {
    return (await media.enumerateDevices()).some(device => device.kind === 'videoinput');
  } catch { return false; }
}

// Device enumeration is passive. Only the explicit start button requests permission.
function watchAvailability(update) {
  const lifecycle = new AbortController();
  const {signal} = lifecycle;
  let generation = 0;
  async function refresh() {
    const ticket = ++generation;
    const available = await canOfferCamera();
    if (!signal.aborted && ticket === generation) update(available,signal);
  }
  navigator.mediaDevices?.addEventListener?.('devicechange',refresh,{signal});
  void refresh();
  return () => lifecycle.abort();
}

export function showHomeCameraHint(lang) {
  const button = document.querySelector('.eco-shortcuts [data-page="instructions"]');
  const manual = button.querySelector('small').textContent;
  return watchAvailability(available => {
    button.querySelector('small').textContent = available
      ? (lang === 'it' ? 'Nome, foto o etichetta' : 'Name, photo or label') : manual;
    button.querySelector('.shortcut-icon').innerHTML = createIconHTML(available ? 'Camera' : 'Search');
  });
}

export function mountGuideCamera(lang) {
  const examples = document.getElementById('guide-examples');
  const scanActions = document.getElementById('label-scan').parentElement;
  const text = labels[lang];
  return watchAvailability((available,signal) => {
    scanActions.hidden = !available;
    const camera = document.getElementById('guide-camera');
    if (camera) {
      camera.parentElement.hidden = !available;
      if (!available) document.getElementById('camera-close').click();
      return;
    }
    if (!available) return;
    examples.insertAdjacentHTML('beforebegin', `
      <p class="guide-actions"><button type="button" id="guide-camera" aria-haspopup="dialog">
        ${createIconHTML('Camera')}${text.title}</button></p>
      <dialog id="camera-dialog" aria-labelledby="camera-title" aria-describedby="camera-privacy camera-warning">
        <h2 id="camera-title">${text.title}</h2>
        <p id="camera-privacy">${text.privacy}</p>
        <p id="camera-warning">${text.warning}</p>
        <video playsinline muted disablepictureinpicture disableremoteplayback hidden></video>
        <p role="status"></p>
        <p class="guide-actions">
          <button type="button" id="camera-start">${text.start}</button>
          <button type="button" id="camera-capture" hidden>${text.capture}</button>
          <button type="button" id="camera-confirm" hidden></button>
          <button type="button" id="camera-close">${text.close}</button>
        </p>
      </dialog>`);
    bindCamera(lang, signal);
  });
}

function bindCamera(lang, signal) {
  let text;
  let readLabel;
  const modal = document.getElementById('camera-dialog');
  const video = modal.querySelector('video');
  const status = modal.querySelector('[role=status]');
  const start = modal.querySelector('#camera-start');
  const capture = modal.querySelector('#camera-capture');
  const confirm = modal.querySelector('#camera-confirm');
  const close = modal.querySelector('#camera-close');
  let current;
  let timer;

  function stopVideo() {
    if (video.srcObject) {
      stop(video.srcObject);
      video.srcObject = null;
    }
    video.hidden = capture.hidden = true;
  }

  function cancel() {
    clearTimeout(timer);
    current?.abort();
    current = undefined;
    stopVideo();
  }

  function dismiss() {
    cancel();
    confirm.value = '';
    confirm.textContent = '';
    if (modal.open) modal.close();
  }

  function finish(message, term) {
    cancel();
    status.textContent = readLabel && term ? message + '\n' + term : message;
    if (term) {
      confirm.textContent = readLabel ? text.edit : text.search + ' «' + term + '»';
      confirm.value = term;
      confirm.hidden = false;
      confirm.focus();
    } else {
      start.hidden = false;
      start.textContent = text.retry;
      start.focus();
    }
  }

  function open(scan) {
    readLabel = scan;
    text = scan ? {...labels[lang], ...scanLabels[lang]} : labels[lang];
    modal.querySelector('#camera-title').textContent = text.title;
    modal.querySelector('#camera-warning').textContent = text.warning;
    capture.textContent = text.capture;
    status.textContent = text.preview;
    start.textContent = text.start;
    start.hidden = false;
    confirm.hidden = true;
    modal.showModal();
  }
  document.getElementById('guide-camera').onclick = () => open(false);
  document.getElementById('label-scan').onclick = () => open(true);
  close.onclick = dismiss;
  confirm.onclick = () => {
    const input = document.getElementById(readLabel ? 'label-text' : 'guide-search');
    input.value = readLabel && input.value.trim() ? input.value.trim() + '\n' + confirm.value : confirm.value;
    dismiss();
    input.dispatchEvent(new Event('input',{bubbles:true}));
    if (readLabel) input.focus();
    else document.getElementById('guide-count').scrollIntoView({block:'nearest'});
  };
  modal.oncancel = dismiss;
  modal.onclose = () => { if (!modal.open) cancel(); };
  signal.addEventListener('abort', dismiss);
  window.addEventListener('pagehide', dismiss, {signal});
  document.addEventListener('visibilitychange', () => { if (document.hidden) dismiss(); }, {signal});

  start.onclick = async () => {
    start.hidden = true;
    close.focus();
    status.textContent = text.waiting;
    current = new AbortController();
    const {signal} = current;
    timer = setTimeout(() => finish(text.unavailable), 30000);
    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        audio:false, video:{ facingMode:{ ideal:'environment' }, width:{ ideal:640 }, height:{ ideal:480 } },
      });
      // Permission prompts cannot be aborted, so always dispose of a late stream.
      if (signal.aborted) { stop(stream); return; }
      video.srcObject = stream;
      stream.getVideoTracks()[0].addEventListener('ended', () => finish(text.unavailable), {signal});
      video.hidden = false;
      await video.play();
      if (signal.aborted) return;
      clearTimeout(timer);
      timer = setTimeout(() => finish(text.unavailable), 60000);
      status.textContent = text.preview;
      capture.hidden = false;
      capture.focus();
    } catch (error) {
      if (!signal.aborted) finish(error.name === 'NotAllowedError' ? text.denied : text.unavailable);
    }
  };

  capture.onclick = async () => {
    const {signal} = current;
    const frame = document.createElement('canvas');
    close.focus();
    try {
      const scale = Math.min(1, 640 / Math.max(video.videoWidth, video.videoHeight));
      frame.width = Math.round(video.videoWidth * scale);
      frame.height = Math.round(video.videoHeight * scale);
      frame.getContext('2d').drawImage(video, 0, 0, frame.width, frame.height);
      stopVideo();
      clearTimeout(timer);
      timer = setTimeout(() => finish(text.unknown), 15000);
      status.textContent = text.busy;
      const term = await classifyFrame(frame, lang, signal, readLabel);
      if (!signal.aborted) finish(term ? text.confirm : text.unknown, term);
    } catch {
      if (!signal.aborted) finish(text.unknown);
    } finally { frame.width = frame.height = 0; }
  };
}
