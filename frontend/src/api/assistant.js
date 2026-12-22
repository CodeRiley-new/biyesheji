import request from '@/utils/request'

const TOKEN_KEY = 'elder_health_exam_token'

/**
 * 解析单个 SSE 事件块。
 * 支持 event 行与多行 data 行；返回 null 表示该块没有有效数据。
 */
function parseEventBlock(block, onEvent) {
  if (!block) return
  const lines = block.split('\n')
  let event = 'message'
  const dataLines = []

  for (const line of lines) {
    if (!line || line.startsWith(':')) continue
    if (line.startsWith('event:')) {
      event = line.slice(6).trim()
    } else if (line.startsWith('data:')) {
      dataLines.push(line.slice(5).replace(/^ /, ''))
    }
  }

  if (!dataLines.length) return
  const raw = dataLines.join('\n')
  let data = raw
  try {
    data = JSON.parse(raw)
  } catch {
    data = raw
  }
  onEvent?.({ event, data })
}

/**
 * 调用 AI 助手流式对话接口（SSE）。
 *
 * 使用 fetch 而非 EventSource，以便携带 Authorization 请求头并支持 AbortController。
 *
 * @param {Object} options
 * @param {number|null} options.conversationId 会话 ID
 * @param {string} options.message 用户消息
 * @param {(payload: {event: string, data: any}) => void} options.onEvent 事件回调
 * @param {AbortSignal} [options.signal] 取消信号
 */
export async function streamChat({ conversationId, message, onEvent, signal }) {
  const token = localStorage.getItem(TOKEN_KEY) || ''
  const headers = { 'Content-Type': 'application/json' }
  if (token) {
    headers.Authorization = `Bearer ${token}`
  }

  const response = await fetch('/api/assistant/chat/stream', {
    method: 'POST',
    headers,
    body: JSON.stringify({
      conversationId: conversationId ?? null,
      message
    }),
    signal
  })

  if (!response.ok) {
    let errorMessage = ''
    try {
      const data = await response.json()
      errorMessage = data?.message || ''
    } catch {
      errorMessage = ''
    }
    const error = new Error(errorMessage || `请求失败（${response.status}）`)
    error.status = response.status
    throw error
  }

  if (!response.body) {
    throw new Error('当前浏览器不支持流式响应，请更换浏览器后重试')
  }

  const reader = response.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''

  const processBuffer = () => {
    // 兼容 \r\n 跨 chunk 的情况：先统一换行符，再按空行切分事件
    buffer = buffer.replace(/\r\n/g, '\n')
    let index = buffer.indexOf('\n\n')
    while (index !== -1) {
      const block = buffer.slice(0, index)
      buffer = buffer.slice(index + 2)
      parseEventBlock(block, onEvent)
      index = buffer.indexOf('\n\n')
    }
  }

  try {
    while (true) {
      const { value, done } = await reader.read()
      if (done) break
      buffer += decoder.decode(value, { stream: true })
      processBuffer()
    }
    buffer += decoder.decode()
    processBuffer()
    // 处理最后一个没有以空行结尾的事件
    if (buffer.trim()) {
      parseEventBlock(buffer, onEvent)
      buffer = ''
    }
  } finally {
    try {
      reader.releaseLock()
    } catch {
      // 忽略释放异常
    }
  }
}

/**
 * AI 预约助手接口。
 */
export const assistantApi = {
  /** 流式对话（SSE） */
  streamChat,
  /** 确认并真正创建预约 */
  confirm(confirmationId) {
    return request.post('/assistant/confirm', { confirmationId })
  }
}

export default assistantApi
