/** Max image size kept on server / allowed on upload. */
export const MAX_IMAGE_BYTES = 100 * 1024 // 100 KB
export const MAX_IMAGE_LABEL = '100 KB'

/**
 * @param {File|null|undefined} file
 * @returns {string|null} error message, or null if ok
 */
export function imageFileTooLarge(file) {
  if (!file) return null
  if (file.size > MAX_IMAGE_BYTES) {
    return `Image must be under ${MAX_IMAGE_LABEL} (this file is ${formatBytes(file.size)})`
  }
  return null
}

/**
 * Read an image file as a data URL after size check.
 * @param {File} file
 * @returns {Promise<string>}
 */
export function readImageAsDataUrl(file) {
  const err = imageFileTooLarge(file)
  if (err) return Promise.reject(new Error(err))
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(String(reader.result || ''))
    reader.onerror = () => reject(new Error('Could not read image'))
    reader.readAsDataURL(file)
  })
}

function formatBytes(n) {
  if (n < 1024) return `${n} B`
  if (n < 1024 * 1024) return `${(n / 1024).toFixed(1)} KB`
  return `${(n / (1024 * 1024)).toFixed(1)} MB`
}
