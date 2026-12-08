import { Capacitor } from '@capacitor/core'
import { Camera, CameraResultType, CameraSource } from '@capacitor/camera'

/** Target compressed size band before upload (~100–180 KB). */
export const TARGET_IMAGE_BYTES = 140 * 1024 // aim ~140 KB
export const MAX_IMAGE_BYTES = 200 * 1024 // hard cap 200 KB (server allows this)
export const MAX_IMAGE_LABEL = '200 KB'

/**
 * @param {File|null|undefined} file
 * @returns {string|null} error message, or null if ok / will compress
 */
export function imageFileTooLarge(file) {
  // Compression handles oversized camera/gallery files; keep for rare callers.
  if (!file) return null
  return null
}

/**
 * Compress any image source to a JPEG data URL within ~100–200 KB.
 * @param {string|Blob|File} source data URL, Blob, or File
 * @param {{ maxBytes?: number, maxEdge?: number }} [opts]
 * @returns {Promise<string>}
 */
export async function compressImageToDataUrl(source, opts = {}) {
  const maxBytes = opts.maxBytes ?? TARGET_IMAGE_BYTES
  const hardMax = opts.hardMaxBytes ?? MAX_IMAGE_BYTES
  let maxEdge = opts.maxEdge ?? 1280

  const dataUrl = await toDataUrl(source)
  const img = await loadImage(dataUrl)

  let { width, height } = fitWithin(img.naturalWidth || img.width, img.naturalHeight || img.height, maxEdge)
  let quality = 0.82
  let best = ''
  let bestSize = Infinity

  for (let pass = 0; pass < 14; pass++) {
    const out = await drawJpeg(img, width, height, quality)
    const size = dataUrlByteLength(out)
    if (size < bestSize) {
      best = out
      bestSize = size
    }
    if (size <= maxBytes) return out
    if (size <= hardMax && quality <= 0.45) return out

    if (quality > 0.42) {
      quality = Math.max(0.38, quality - 0.1)
    } else {
      width = Math.max(320, Math.round(width * 0.82))
      height = Math.max(320, Math.round(height * 0.82))
      quality = 0.72
    }
  }

  if (best && bestSize <= hardMax) return best
  throw new Error(`Could not compress image under ${MAX_IMAGE_LABEL}`)
}

/**
 * Read an image file as a compressed data URL.
 * @param {File} file
 * @returns {Promise<string>}
 */
export function readImageAsDataUrl(file) {
  if (!file) return Promise.reject(new Error('No image selected'))
  return compressImageToDataUrl(file)
}

/**
 * Native: Camera / Photos prompt. Web: hidden file input.
 * @param {{ source?: 'prompt'|'camera'|'photos' }} [opts]
 * @returns {Promise<string|null>} compressed data URL, or null if cancelled
 */
export async function pickCompressedPhoto(opts = {}) {
  const source = opts.source || 'prompt'

  if (Capacitor.isNativePlatform()) {
    try {
      const photo = await Camera.getPhoto({
        quality: 90,
        allowEditing: false,
        resultType: CameraResultType.DataUrl,
        source: toCameraSource(source),
        correctOrientation: true,
        saveToGallery: false,
      })
      if (!photo?.dataUrl) return null
      return compressImageToDataUrl(photo.dataUrl)
    } catch (e) {
      const msg = String(e?.message || e || '')
      if (/cancel|user cancelled|User cancelled/i.test(msg)) return null
      throw new Error(msg || 'Could not open camera or photo library')
    }
  }

  const file = await pickFileFromBrowser(source === 'camera')
  if (!file) return null
  return compressImageToDataUrl(file)
}

function toCameraSource(source) {
  if (source === 'camera') return CameraSource.Camera
  if (source === 'photos') return CameraSource.Photos
  return CameraSource.Prompt
}

function pickFileFromBrowser(preferCamera) {
  return new Promise((resolve) => {
    const input = document.createElement('input')
    input.type = 'file'
    input.accept = 'image/*'
    if (preferCamera) input.setAttribute('capture', 'environment')
    input.style.display = 'none'
    const cleanup = () => {
      input.remove()
    }
    input.addEventListener('change', () => {
      const file = input.files?.[0] || null
      cleanup()
      resolve(file)
    })
    // If user dismisses picker, change may never fire — resolve null on focus return.
    const onFocus = () => {
      setTimeout(() => {
        if (!input.files?.length) {
          cleanup()
          resolve(null)
        }
      }, 600)
      window.removeEventListener('focus', onFocus)
    }
    window.addEventListener('focus', onFocus)
    document.body.appendChild(input)
    input.click()
  })
}

async function toDataUrl(source) {
  if (typeof source === 'string') return source
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(String(reader.result || ''))
    reader.onerror = () => reject(new Error('Could not read image'))
    reader.readAsDataURL(source)
  })
}

function loadImage(dataUrl) {
  return new Promise((resolve, reject) => {
    const img = new Image()
    img.onload = () => resolve(img)
    img.onerror = () => reject(new Error('Could not decode image'))
    img.src = dataUrl
  })
}

function fitWithin(w, h, maxEdge) {
  if (!w || !h) return { width: maxEdge, height: maxEdge }
  const scale = Math.min(1, maxEdge / Math.max(w, h))
  return {
    width: Math.max(1, Math.round(w * scale)),
    height: Math.max(1, Math.round(h * scale)),
  }
}

function drawJpeg(img, width, height, quality) {
  return new Promise((resolve, reject) => {
    const canvas = document.createElement('canvas')
    canvas.width = width
    canvas.height = height
    const ctx = canvas.getContext('2d')
    if (!ctx) {
      reject(new Error('Could not compress image'))
      return
    }
    ctx.fillStyle = '#ffffff'
    ctx.fillRect(0, 0, width, height)
    ctx.drawImage(img, 0, 0, width, height)
    resolve(canvas.toDataURL('image/jpeg', quality))
  })
}

function dataUrlByteLength(dataUrl) {
  const i = dataUrl.indexOf(',')
  const b64 = i >= 0 ? dataUrl.slice(i + 1) : dataUrl
  // base64 length → approximate decoded bytes
  const padding = b64.endsWith('==') ? 2 : b64.endsWith('=') ? 1 : 0
  return Math.max(0, Math.floor((b64.length * 3) / 4) - padding)
}

export function formatBytes(n) {
  if (n < 1024) return `${n} B`
  if (n < 1024 * 1024) return `${(n / 1024).toFixed(1)} KB`
  return `${(n / (1024 * 1024)).toFixed(1)} MB`
}
