<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { assistantApi } from '@/api/assistant'

const CONVERSATION_KEY_PREFIX = 'elder_health_exam_ai_conversation_'
const MAX_INPUT_CHARS = 500

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

const isElder = computed(() => userStore.role === 'ELDER')
const isAdmin = computed(() =>
  ['COMMUNITY_ADMIN', 'SYS_ADMIN'].includes(userStore.role)
)
const canUse = computed(() => isElder.value || isAdmin.value)
const assistantTitle = computed(() => (isAdmin.value ? '派单助手' : '预约助手'))

const elderQuickQuestions = ['帮我预约体检', '查一下我的预约', '有哪些体检套餐', '查看我的健康趋势']
const adminQuickQuestions = [
  '有哪些待派单？',
  '把最近的待派单派给合适的医生',
  '查看某条预约可派给哪些医生',
  '派单规则是什么？'
]
const quickQuestions = computed(() =>
  isAdmin.value ? adminQuickQuestions : elderQuickQuestions
)
const welcomeLines = computed(() =>
  isAdmin.value
    ? [
        '您好，我是派单助手，可以帮您查询待派单预约、查看可接单医生，并准备派单或改派。',
        '所有写操作都会先生成确认卡片，请您核对后再确认。'
      ]
    : [
        '您好，我可以帮您查询体检套餐、预约可预约的上门时段、取消或修改待派单预约、查看健康趋势，也可以回答常见问题。',
        '请告诉我您想办理什么？'
      ]
)

const visible = ref(false)
const input = ref('')
const sending = ref(false)
const messages = ref([])
const listRef = ref(null)
const conversationId = ref(loadConversationId())

let controller = null

// ==================== 悬浮面板布局（拖动 / 缩放 / 最大化 / 持久化） ====================
const PANEL_LAYOUT_KEY_PREFIX = 'elder_health_exam_ai_panel_'
const PANEL_DEFAULT_WIDTH = 480
const PANEL_DEFAULT_HEIGHT = 680
const PANEL_MIN_WIDTH = 360
const PANEL_MIN_HEIGHT = 480
const PANEL_MARGIN = 8

const viewport = reactive({
  width: typeof window !== 'undefined' ? window.innerWidth : 1280,
  height: typeof window !== 'undefined' ? window.innerHeight : 800
})
const isMobile = computed(() => viewport.width < 768)
const layout = reactive({
  x: 0,
  y: 0,
  width: PANEL_DEFAULT_WIDTH,
  height: PANEL_DEFAULT_HEIGHT
})
const maximized = ref(false)
const dragging = ref(false)
const resizing = ref(false)
let preMaximize = null
let dragState = null
let resizeState = null

function panelLayoutKey() {
  const uid = userStore.userInfo?.userId
  return uid ? `${PANEL_LAYOUT_KEY_PREFIX}${uid}` : ''
}

function nowViewportLimits() {
  const vw = Math.max(320, window.innerWidth || viewport.width)
  const vh = Math.max(420, window.innerHeight || viewport.height)
  const margin = PANEL_MARGIN
  const maxW = Math.max(320, Math.min(Math.floor(vw * 0.92), vw - margin * 2))
  const maxH = Math.max(420, Math.min(Math.floor(vh * 0.88), vh - margin * 2))
  return {
    vw,
    vh,
    margin,
    maxW,
    maxH,
    minW: Math.min(PANEL_MIN_WIDTH, maxW),
    minH: Math.min(PANEL_MIN_HEIGHT, maxH)
  }
}

function clampNumber(value, min, max) {
  return Math.min(Math.max(value, min), max)
}

function clampLayout(next) {
  const limits = nowViewportLimits()
  const width = clampNumber(next.width, limits.minW, limits.maxW)
  const height = clampNumber(next.height, limits.minH, limits.maxH)
  const maxX = Math.max(limits.margin, limits.vw - width - limits.margin)
  const maxY = Math.max(limits.margin, limits.vh - height - limits.margin)
  return {
    x: clampNumber(next.x, limits.margin, maxX),
    y: clampNumber(next.y, limits.margin, maxY),
    width,
    height
  }
}

function applyLayout(next) {
  const clamped = clampLayout(next)
  layout.x = clamped.x
  layout.y = clamped.y
  layout.width = clamped.width
  layout.height = clamped.height
}

function defaultLayout() {
  const limits = nowViewportLimits()
  const width = Math.min(PANEL_DEFAULT_WIDTH, limits.maxW)
  const height = Math.min(PANEL_DEFAULT_HEIGHT, limits.maxH)
  return clampLayout({
    x: limits.vw - width - 24,
    y: limits.vh - height - 24,
    width,
    height
  })
}

function loadPanelLayout() {
  maximized.value = false
  preMaximize = null
  cancelPanelInteractions()
  const key = panelLayoutKey()
  if (!key) {
    applyLayout(defaultLayout())
    return
  }
  try {
    const raw = localStorage.getItem(key)
    if (!raw) {
      applyLayout(defaultLayout())
      return
    }
    const data = JSON.parse(raw)
    const width = Number(data?.width)
    const height = Number(data?.height)
    const x = Number(data?.x)
    const y = Number(data?.y)
    if (![width, height, x, y].every(Number.isFinite)) {
      applyLayout(defaultLayout())
      return
    }
    applyLayout({ x, y, width, height })
    const pre = data?.preMaximize
    if (pre && [pre.x, pre.y, pre.width, pre.height].every(Number.isFinite)) {
      preMaximize = {
        x: Number(pre.x),
        y: Number(pre.y),
        width: Number(pre.width),
        height: Number(pre.height)
      }
    }
    maximized.value = !!data?.maximized
  } catch (e) {
    applyLayout(defaultLayout())
  }
}

function persistLayout() {
  const key = panelLayoutKey()
  if (!key) return
  try {
    localStorage.setItem(
      key,
      JSON.stringify({
        x: layout.x,
        y: layout.y,
        width: layout.width,
        height: layout.height,
        maximized: maximized.value,
        preMaximize
      })
    )
  } catch (e) {
    // 忽略本地存储异常
  }
}

const panelStyle = computed(() => {
  if (isMobile.value) {
    return {
      left: '0px',
      top: '0px',
      width: `${viewport.width}px`,
      height: `${viewport.height}px`,
      borderRadius: '0px'
    }
  }
  if (maximized.value) {
    return {
      left: '8px',
      top: '8px',
      width: 'calc(100vw - 16px)',
      height: 'calc(100vh - 16px)',
      borderRadius: '18px'
    }
  }
  return {
    left: `${layout.x}px`,
    top: `${layout.y}px`,
    width: `${layout.width}px`,
    height: `${layout.height}px`
  }
})

function toggleMaximize() {
  if (isMobile.value) return
  if (!maximized.value) {
    preMaximize = { x: layout.x, y: layout.y, width: layout.width, height: layout.height }
    maximized.value = true
  } else {
    maximized.value = false
    if (preMaximize) {
      applyLayout(preMaximize)
    }
  }
  cancelPanelInteractions()
  persistLayout()
}

function resetLayout() {
  maximized.value = false
  preMaximize = null
  cancelPanelInteractions()
  applyLayout(defaultLayout())
  persistLayout()
}

function onHeaderPointerDown(event) {
  if (isMobile.value || maximized.value) return
  if (event.pointerType === 'mouse' && event.button !== 0) return
  if (event.target?.closest?.('[data-no-drag="true"], button, input, textarea, select, a')) return
  const header = event.currentTarget
  dragState = {
    pointerId: event.pointerId,
    startX: event.clientX,
    startY: event.clientY,
    originX: layout.x,
    originY: layout.y
  }
  dragging.value = true
  try {
    header.setPointerCapture(event.pointerId)
  } catch (e) {
    // 忽略指针捕获异常
  }
  event.preventDefault()
}

function onHeaderPointerMove(event) {
  if (!dragState || event.pointerId !== dragState.pointerId) return
  const limits = nowViewportLimits()
  const nextX = dragState.originX + (event.clientX - dragState.startX)
  const nextY = dragState.originY + (event.clientY - dragState.startY)
  const maxX = Math.max(limits.margin, limits.vw - layout.width - limits.margin)
  const maxY = Math.max(limits.margin, limits.vh - layout.height - limits.margin)
  layout.x = clampNumber(nextX, limits.margin, maxX)
  layout.y = clampNumber(nextY, limits.margin, maxY)
}

function onHeaderPointerUp(event) {
  if (!dragState || event.pointerId !== dragState.pointerId) return
  const header = event.currentTarget
  try {
    if (header.hasPointerCapture && header.hasPointerCapture(event.pointerId)) {
      header.releasePointerCapture(event.pointerId)
    }
  } catch (e) {
    // 忽略释放异常
  }
  dragState = null
  dragging.value = false
  persistLayout()
}

function onResizePointerDown(event, direction) {
  if (isMobile.value || maximized.value) return
  if (event.pointerType === 'mouse' && event.button !== 0) return
  const handle = event.currentTarget
  resizeState = {
    pointerId: event.pointerId,
    direction,
    startX: event.clientX,
    startY: event.clientY,
    startW: layout.width,
    startH: layout.height
  }
  resizing.value = true
  try {
    handle.setPointerCapture(event.pointerId)
  } catch (e) {
    // 忽略指针捕获异常
  }
  event.preventDefault()
  event.stopPropagation()
}

function onResizePointerMove(event) {
  if (!resizeState || event.pointerId !== resizeState.pointerId) return
  const limits = nowViewportLimits()
  const direction = resizeState.direction
  if (direction.includes('e')) {
    const availableMax = Math.max(limits.minW, Math.min(limits.maxW, limits.vw - layout.x - limits.margin))
    layout.width = clampNumber(
      resizeState.startW + (event.clientX - resizeState.startX),
      limits.minW,
      availableMax
    )
  }
  if (direction.includes('s')) {
    const availableMax = Math.max(limits.minH, Math.min(limits.maxH, limits.vh - layout.y - limits.margin))
    layout.height = clampNumber(
      resizeState.startH + (event.clientY - resizeState.startY),
      limits.minH,
      availableMax
    )
  }
}

function onResizePointerUp(event) {
  if (!resizeState || event.pointerId !== resizeState.pointerId) return
  const handle = event.currentTarget
  try {
    if (handle.hasPointerCapture && handle.hasPointerCapture(event.pointerId)) {
      handle.releasePointerCapture(event.pointerId)
    }
  } catch (e) {
    // 忽略释放异常
  }
  resizeState = null
  resizing.value = false
  persistLayout()
}

function cancelPanelInteractions() {
  dragState = null
  resizeState = null
  dragging.value = false
  resizing.value = false
}

function handleWindowResize() {
  viewport.width = window.innerWidth
  viewport.height = window.innerHeight
  cancelPanelInteractions()
  if (viewport.width >= 768) {
    applyLayout({ ...layout })
    persistLayout()
  }
}

function handleWindowKeydown(event) {
  if (event.key === 'Escape' && visible.value) {
    visible.value = false
  }
}

// ==================== 会话 ID（按当前用户隔离） ====================
function conversationStorageKey() {
  const uid = userStore.userInfo?.userId
  return uid ? `${CONVERSATION_KEY_PREFIX}${uid}` : ''
}

function loadConversationId() {
  const key = conversationStorageKey()
  if (!key) return null
  const raw = localStorage.getItem(key)
  if (!raw) return null
  const num = Number(raw)
  return Number.isFinite(num) && num > 0 ? num : null
}

function saveConversationId(id) {
  conversationId.value = id || null
  const key = conversationStorageKey()
  if (!key) return
  if (id) {
    localStorage.setItem(key, String(id))
  } else {
    localStorage.removeItem(key)
  }
}

// ==================== 语音输入（浏览器原生 SpeechRecognition） ====================
const SpeechRecognitionCtor =
  typeof window !== 'undefined'
    ? window.SpeechRecognition || window.webkitSpeechRecognition
    : null
const voiceSupported = ref(!!SpeechRecognitionCtor)
const listening = ref(false)
let recognition = null
let voiceBaseText = ''
let truncatedWarned = false

const voiceTip = computed(() => {
  if (!voiceSupported.value) {
    return '当前浏览器不支持语音输入，请使用 Chrome 或 Edge'
  }
  return listening.value ? '点击停止语音输入' : '点击开始语音输入'
})

function toggleVoice() {
  if (!voiceSupported.value) {
    ElMessage.warning('当前浏览器不支持语音输入，请使用 Chrome 或 Edge')
    return
  }
  if (listening.value) {
    stopVoice()
    return
  }
  startVoice()
}

function startVoice() {
  if (!SpeechRecognitionCtor || listening.value) return
  try {
    recognition = new SpeechRecognitionCtor()
    recognition.lang = 'zh-CN'
    recognition.continuous = false
    recognition.interimResults = true
    voiceBaseText = input.value || ''
    truncatedWarned = false
    recognition.onstart = () => {
      listening.value = true
    }
    recognition.onresult = (event) => {
      let finalText = ''
      let interimText = ''
      for (let i = 0; i < event.results.length; i += 1) {
        const result = event.results[i]
        const transcript = result && result[0] ? result[0].transcript : ''
        if (result && result.isFinal) {
          finalText += transcript
        } else {
          interimText += transcript
        }
      }
      const combined = voiceBaseText + finalText + interimText
      if (combined.length > MAX_INPUT_CHARS) {
        input.value = combined.slice(0, MAX_INPUT_CHARS)
        if (!truncatedWarned) {
          truncatedWarned = true
          ElMessage.warning(`语音识别内容超过 ${MAX_INPUT_CHARS} 字，已截断`)
        }
      } else {
        input.value = combined
      }
    }
    recognition.onerror = (event) => {
      const code = event?.error
      const map = {
        'not-allowed': '没有麦克风权限，请在浏览器中允许访问麦克风',
        'service-not-allowed': '当前浏览器不允许使用语音识别服务',
        'no-speech': '没有听到您说话，请再试一次',
        'audio-capture': '未检测到麦克风设备',
        network: '语音识别需要网络，请检查网络后重试',
        aborted: '语音输入已取消'
      }
      const message = map[code] || '语音识别失败，请稍后重试'
      if (code === 'aborted') {
        ElMessage.info(message)
      } else {
        ElMessage.warning(message)
      }
      listening.value = false
    }
    recognition.onend = () => {
      listening.value = false
      recognition = null
    }
    recognition.start()
  } catch (e) {
    recognition = null
    listening.value = false
    ElMessage.warning('当前浏览器无法启动语音输入，请使用 Chrome 或 Edge')
  }
}

function stopVoice() {
  if (recognition) {
    try {
      recognition.stop()
    } catch (e) {
      // 忽略停止异常
    }
  }
  listening.value = false
}

// ==================== 会话与生命周期 ====================
async function scrollToBottom() {
  await nextTick()
  const el = listRef.value
  if (el) {
    el.scrollTop = el.scrollHeight
  }
}

function startNewConversation() {
  if (sending.value) {
    stop()
  }
  stopVoice()
  messages.value = []
  input.value = ''
  saveConversationId(null)
}

function stop() {
  if (controller) {
    controller.abort()
  }
}

function goAppointment() {
  visible.value = false
  router.push('/appointment')
}

watch(
  () => userStore.userInfo?.userId,
  () => {
    stopVoice()
    stop()
    messages.value = []
    input.value = ''
    conversationId.value = loadConversationId()
    loadPanelLayout()
  }
)
watch(visible, (val) => {
  if (!val) {
    stopVoice()
    stop()
    cancelPanelInteractions()
  }
})
watch(
  () => route.fullPath,
  () => {
    stopVoice()
  }
)

// ==================== 发送消息 ====================
async function send(text) {
  const content = String(text ?? input.value).trim()
  if (sending.value) return
  if (!content) {
    ElMessage.warning('请输入您想咨询的内容')
    return
  }
  if (content.length > MAX_INPUT_CHARS) {
    ElMessage.warning(`消息内容不能超过 ${MAX_INPUT_CHARS} 字`)
    return
  }
  stopVoice()

  input.value = ''
  messages.value.push({ role: 'user', content })

  const reply = reactive({
    role: 'assistant',
    content: '',
    tools: [],
    confirmation: null,
    error: ''
  })
  messages.value.push(reply)
  sending.value = true
  controller = new AbortController()
  scrollToBottom()

  try {
    await assistantApi.streamChat({
      conversationId: conversationId.value,
      message: content,
      signal: controller.signal,
      onEvent: ({ event, data }) => {
        if (event === 'delta') {
          reply.content += data?.content || ''
          scrollToBottom()
        } else if (event === 'tool') {
          handleToolEvent(reply, data)
          scrollToBottom()
        } else if (event === 'confirmation') {
          reply.confirmation = {
            ...(data || {}),
            state: 'pending',
            message: '',
            result: null
          }
          scrollToBottom()
        } else if (event === 'error') {
          if (data?.code === 403) {
            // 会话失效时清空当前 conversationId，避免继续重试旧 ID
            saveConversationId(null)
            reply.error = `${data?.message || '会话已失效'}，已重置当前会话，请重新发送消息`
          } else {
            reply.error = data?.message || '助手出错了，请稍后再试'
          }
          scrollToBottom()
        } else if (event === 'done') {
          if (data?.conversationId) {
            saveConversationId(data.conversationId)
          }
        }
      }
    })
    if (!reply.content && !reply.confirmation && !reply.error) {
      reply.error = '助手暂时没有返回内容，请换一种说法再试'
    }
  } catch (e) {
    if (e?.name === 'AbortError') {
      if (!reply.content) {
        reply.error = '已停止生成'
      }
    } else if (e?.status === 401) {
      userStore.clear()
      ElMessage.error('登录已过期，请重新登录')
      visible.value = false
      router.push('/login')
    } else if (e?.status === 403) {
      saveConversationId(null)
      reply.error = `${e?.message || '没有访问权限'}，已重置当前会话，请重新发送消息`
    } else {
      reply.error = e?.message || '网络异常，请稍后重试'
    }
  } finally {
    sending.value = false
    controller = null
    scrollToBottom()
  }
}

function handleToolEvent(reply, data) {
  if (!data) return
  if (data.status === 'start') {
    reply.tools.push({
      name: data.name,
      label: data.label || '正在处理',
      endLabel: '',
      status: 'start',
      success: null
    })
    return
  }
  if (data.status === 'end') {
    for (let i = reply.tools.length - 1; i >= 0; i -= 1) {
      const tool = reply.tools[i]
      if (tool.name === data.name && tool.status === 'start') {
        tool.status = 'end'
        tool.success = data.success !== false
        tool.endLabel = data.label || tool.label
        return
      }
    }
  }
}

// ==================== 确认卡片 ====================
function actionOf(card) {
  return card?.action || 'CREATE_APPOINTMENT'
}

function cardTitle(card) {
  if (card?.title) return card.title
  switch (actionOf(card)) {
    case 'CANCEL_APPOINTMENT':
      return '确认取消预约'
    case 'MODIFY_APPOINTMENT':
      return '确认修改预约'
    case 'DISPATCH_APPOINTMENT':
      return card?.summary?.reassign ? '确认改派' : '确认派单'
    case 'CREATE_APPOINTMENT':
    default:
      return '确认预约'
  }
}

function confirmButtonText(card) {
  switch (actionOf(card)) {
    case 'CANCEL_APPOINTMENT':
      return '确认取消'
    case 'MODIFY_APPOINTMENT':
      return '确认修改'
    case 'DISPATCH_APPOINTMENT':
      return card?.summary?.reassign ? '确认改派' : '确认派单'
    case 'CREATE_APPOINTMENT':
    default:
      return '确认提交'
  }
}

function cancelButtonText(card) {
  switch (actionOf(card)) {
    case 'CANCEL_APPOINTMENT':
      return '再想想'
    case 'MODIFY_APPOINTMENT':
      return '暂不修改'
    case 'DISPATCH_APPOINTMENT':
      return card?.summary?.reassign ? '暂不改派' : '暂不派单'
    case 'CREATE_APPOINTMENT':
    default:
      return '暂不预约'
  }
}

function declinedTip(card) {
  switch (actionOf(card)) {
    case 'CANCEL_APPOINTMENT':
      return '已保留该预约，您可以继续告诉我新的需求。'
    case 'MODIFY_APPOINTMENT':
      return '已暂不修改，原预约保持不变。'
    case 'DISPATCH_APPOINTMENT':
      return '已暂不派单，您可以让助手重新查询或选择其他医生。'
    case 'CREATE_APPOINTMENT':
    default:
      return '已暂不预约，您可以继续告诉我新的需求。'
  }
}

function successText(card) {
  const no = card?.result?.appointmentNo || card?.summary?.appointmentNo || ''
  const suffix = no ? `，单号 ${no}` : ''
  switch (actionOf(card)) {
    case 'CANCEL_APPOINTMENT':
      return `预约已取消${suffix}`
    case 'MODIFY_APPOINTMENT':
      return `预约已修改${suffix}`
    case 'DISPATCH_APPOINTMENT':
      return `${card?.result?.message || (card?.summary?.reassign ? '改派成功' : '派单成功')}${suffix}`
    case 'CREATE_APPOINTMENT':
    default:
      return `预约成功${suffix}`
  }
}

function failDefaultText(card) {
  switch (actionOf(card)) {
    case 'CANCEL_APPOINTMENT':
      return '取消预约失败，请重新发起'
    case 'MODIFY_APPOINTMENT':
      return '修改预约失败，请重新发起'
    case 'DISPATCH_APPOINTMENT':
      return '派单失败，请重新查询后发起'
    case 'CREATE_APPOINTMENT':
    default:
      return '预约提交失败，请重新发起预约'
  }
}

async function handleConfirm(msg) {
  const card = msg?.confirmation
  if (!card || card.state !== 'pending') return
  card.state = 'confirming'
  card.message = ''
  try {
    const res = await assistantApi.confirm(card.confirmationId)
    card.state = 'success'
    card.result = res?.data || {}
    ElMessage.success(successText(card))
  } catch (e) {
    card.state = 'failed'
    card.message = e?.message || failDefaultText(card)
  }
  scrollToBottom()
}

function cancelConfirmation(msg) {
  const card = msg?.confirmation
  if (!card || card.state !== 'pending') return
  card.state = 'cancelled'
}

onMounted(() => {
  loadPanelLayout()
  window.addEventListener('resize', handleWindowResize)
  window.addEventListener('keydown', handleWindowKeydown)
})

onBeforeUnmount(() => {
  stopVoice()
  stop()
  cancelPanelInteractions()
  window.removeEventListener('resize', handleWindowResize)
  window.removeEventListener('keydown', handleWindowKeydown)
})
</script>

<template>
  <div v-if="canUse">
    <el-button
      v-if="!visible"
      class="assistant-fab"
      type="primary"
      round
      size="large"
      title="打开 AI 助手"
      aria-label="打开 AI 助手"
      @click="visible = true"
    >
      <el-icon :size="22"><ChatDotRound /></el-icon>
      <span>{{ assistantTitle }}</span>
    </el-button>

    <Teleport to="body">
      <section
        v-if="visible"
        class="assistant-panel"
        :class="{
          'is-mobile': isMobile,
          'is-maximized': maximized,
          'is-dragging': dragging,
          'is-resizing': resizing
        }"
        :style="panelStyle"
        role="dialog"
        aria-label="AI 助手"
      >
        <header
          class="assistant-header"
          :class="{ 'is-draggable': !isMobile && !maximized }"
          @pointerdown="onHeaderPointerDown"
          @pointermove="onHeaderPointerMove"
          @pointerup="onHeaderPointerUp"
          @pointercancel="onHeaderPointerUp"
        >
          <div class="assistant-title">
            <span class="title-icon">
              <el-icon :size="22"><ChatDotRound /></el-icon>
            </span>
            <div class="title-text">
              <span class="title-main">{{ assistantTitle }}</span>
              <span class="title-status"><i class="online-dot"></i>在线</span>
            </div>
          </div>
          <div class="assistant-actions" data-no-drag="true">
            <el-button
              class="header-btn text-btn"
              round
              size="small"
              title="开始新对话"
              aria-label="开始新对话"
              @click="startNewConversation"
            >
              新对话
            </el-button>
            <el-button
              v-if="!isMobile"
              class="header-btn icon-btn"
              circle
              size="small"
              :title="maximized ? '还原窗口' : '最大化'"
              :aria-label="maximized ? '还原窗口' : '最大化'"
              @click="toggleMaximize"
            >
              <el-icon>
                <FullScreen v-if="!maximized" />
                <CopyDocument v-else />
              </el-icon>
            </el-button>
            <el-button
              class="header-btn icon-btn"
              circle
              size="small"
              title="重置布局"
              aria-label="重置布局"
              @click="resetLayout"
            >
              <el-icon><RefreshRight /></el-icon>
            </el-button>
            <el-button
              class="header-btn icon-btn close-btn"
              circle
              size="small"
              title="关闭助手"
              aria-label="关闭助手"
              @click="visible = false"
            >
              <el-icon><Close /></el-icon>
            </el-button>
          </div>
        </header>

        <div ref="listRef" class="assistant-messages">
          <div v-if="!messages.length" class="assistant-empty">
            <p v-for="(line, idx) in welcomeLines" :key="idx">{{ line }}</p>
          </div>

          <div
            v-for="(msg, index) in messages"
            :key="index"
            :class="['message-row', msg.role === 'user' ? 'is-user' : 'is-assistant']"
          >
            <div class="message-bubble">
              <div v-if="msg.content" class="message-text">{{ msg.content }}</div>

              <div
                v-if="index === messages.length - 1 && msg.role === 'assistant' && sending && !msg.content && !msg.error && (!msg.tools || !msg.tools.length)"
                class="typing-indicator"
                aria-live="polite"
              >
                <span class="typing-dot"></span>
                <span class="typing-dot"></span>
                <span class="typing-dot"></span>
                <span class="typing-text">正在思考，请稍候…</span>
              </div>

              <div v-if="msg.role === 'assistant' && msg.tools && msg.tools.length" class="tool-list">
                <div v-for="(tool, toolIndex) in msg.tools" :key="toolIndex" class="tool-item">
                  <el-icon v-if="tool.status === 'start'" class="is-loading"><Loading /></el-icon>
                  <el-icon v-else-if="tool.success === false" color="#f56c6c"><WarningFilled /></el-icon>
                  <el-icon v-else color="#67c23a"><CircleCheckFilled /></el-icon>
                  <span>{{ tool.status === 'start' ? tool.label : (tool.endLabel || tool.label) }}</span>
                </div>
              </div>

              <div v-if="msg.error" class="message-error">
                <el-icon><WarningFilled /></el-icon>
                <span>{{ msg.error }}</span>
              </div>

              <!-- 待确认动作卡片：按 action 展示不同标题与内容 -->
              <div v-if="msg.confirmation" class="confirm-card">
                <template v-if="msg.confirmation.state === 'success'">
                  <div class="confirm-success">
                    <el-icon :size="22" color="#2f9e5b"><CircleCheckFilled /></el-icon>
                    <span>{{ successText(msg.confirmation) }}</span>
                  </div>
                  <div class="confirm-actions">
                    <el-button type="primary" round size="large" @click="goAppointment">
                      去预约管理查看
                    </el-button>
                  </div>
                </template>

                <template v-else-if="msg.confirmation.state === 'cancelled'">
                  <div class="confirm-tip">{{ declinedTip(msg.confirmation) }}</div>
                </template>

                <template v-else>
                  <div class="confirm-title">{{ cardTitle(msg.confirmation) }}</div>

                  <template v-if="actionOf(msg.confirmation) === 'CREATE_APPOINTMENT'">
                    <div class="confirm-row">
                      <span class="confirm-label">老人：</span>
                      <span>{{ msg.confirmation.summary?.elderlyName || '-' }}</span>
                    </div>
                    <div class="confirm-row">
                      <span class="confirm-label">套餐：</span>
                      <span>{{ msg.confirmation.summary?.packageName || '-' }}</span>
                    </div>
                    <div class="confirm-row">
                      <span class="confirm-label">时间：</span>
                      <span>{{ msg.confirmation.summary?.appointmentTime || '-' }}</span>
                    </div>
                    <div class="confirm-row">
                      <span class="confirm-label">地址：</span>
                      <span>{{ msg.confirmation.summary?.address || '-' }}</span>
                    </div>
                    <div class="confirm-row">
                      <span class="confirm-label">联系人：</span>
                      <span>{{ msg.confirmation.summary?.contactName || '-' }}</span>
                    </div>
                    <div class="confirm-row">
                      <span class="confirm-label">电话：</span>
                      <span>{{ msg.confirmation.summary?.contactPhone || '-' }}</span>
                    </div>
                    <div class="confirm-row">
                      <span class="confirm-label">价格：</span>
                      <span>¥{{ msg.confirmation.summary?.price ?? '-' }} 元</span>
                    </div>
                  </template>

                  <template v-else-if="actionOf(msg.confirmation) === 'CANCEL_APPOINTMENT'">
                    <div class="confirm-row">
                      <span class="confirm-label">预约号：</span>
                      <span>{{ msg.confirmation.summary?.appointmentNo || '-' }}</span>
                    </div>
                    <div class="confirm-row">
                      <span class="confirm-label">老人：</span>
                      <span>{{ msg.confirmation.summary?.elderlyName || '-' }}</span>
                    </div>
                    <div class="confirm-row">
                      <span class="confirm-label">套餐：</span>
                      <span>{{ msg.confirmation.summary?.packageName || '-' }}</span>
                    </div>
                    <div class="confirm-row">
                      <span class="confirm-label">时间：</span>
                      <span>{{ msg.confirmation.summary?.appointmentTime || '-' }}</span>
                    </div>
                    <div class="confirm-row">
                      <span class="confirm-label">状态：</span>
                      <span>{{ msg.confirmation.summary?.statusLabel || '-' }}</span>
                    </div>
                    <div class="confirm-row">
                      <span class="confirm-label">原因：</span>
                      <span>{{ msg.confirmation.summary?.reason || '-' }}</span>
                    </div>
                  </template>

                  <template v-else-if="actionOf(msg.confirmation) === 'MODIFY_APPOINTMENT'">
                    <div class="confirm-row">
                      <span class="confirm-label">预约号：</span>
                      <span>{{ msg.confirmation.summary?.appointmentNo || '-' }}</span>
                    </div>
                    <div class="confirm-row">
                      <span class="confirm-label">老人：</span>
                      <span>{{ msg.confirmation.summary?.elderlyName || '-' }}</span>
                    </div>
                    <div class="confirm-row">
                      <span class="confirm-label">套餐：</span>
                      <span>{{ msg.confirmation.summary?.packageName || '-' }}</span>
                    </div>
                    <div class="confirm-row">
                      <span class="confirm-label">时间：</span>
                      <span>{{ msg.confirmation.summary?.appointmentTime || '-' }}</span>
                    </div>
                    <div class="confirm-changes">
                      <div class="confirm-subtitle">修改内容：</div>
                      <div
                        v-for="(change, changeIndex) in (msg.confirmation.summary?.changes || [])"
                        :key="changeIndex"
                        class="confirm-change"
                      >
                        <span class="confirm-change-field">{{ change.field }}：</span>
                        <span class="change-before">{{ change.before }}</span>
                        <span class="change-arrow">→</span>
                        <span class="change-after">{{ change.after }}</span>
                      </div>
                    </div>
                  </template>

                  <template v-else-if="actionOf(msg.confirmation) === 'DISPATCH_APPOINTMENT'">
                    <div class="confirm-row">
                      <span class="confirm-label">预约号：</span>
                      <span>{{ msg.confirmation.summary?.appointmentNo || '-' }}</span>
                    </div>
                    <div class="confirm-row">
                      <span class="confirm-label">老人：</span>
                      <span>{{ msg.confirmation.summary?.elderlyName || '-' }}</span>
                    </div>
                    <div class="confirm-row">
                      <span class="confirm-label">时间：</span>
                      <span>{{ msg.confirmation.summary?.appointmentTime || '-' }}</span>
                    </div>
                    <div class="confirm-row">
                      <span class="confirm-label">原医生：</span>
                      <span>{{ msg.confirmation.summary?.oldDoctorName || '（未派单）' }}</span>
                    </div>
                    <div class="confirm-row">
                      <span class="confirm-label">新医生：</span>
                      <span>{{ msg.confirmation.summary?.newDoctorName || '-' }}</span>
                    </div>
                    <div class="confirm-row">
                      <span class="confirm-label">排班：</span>
                      <span>
                        {{ msg.confirmation.summary?.scheduleDate || '-' }}
                        {{ msg.confirmation.summary?.scheduleStart || '' }}-{{ msg.confirmation.summary?.scheduleEnd || '' }}
                      </span>
                    </div>
                    <div class="confirm-row">
                      <span class="confirm-label">名额：</span>
                      <span>剩余 {{ msg.confirmation.summary?.remaining ?? '-' }} 个</span>
                    </div>
                  </template>

                  <div v-if="msg.confirmation.state === 'failed'" class="confirm-error">
                    {{ msg.confirmation.message || failDefaultText(msg.confirmation) }}
                  </div>
                  <div v-if="msg.confirmation.state === 'confirming'" class="confirm-tip">
                    正在提交，请稍候…
                  </div>

                  <div class="confirm-actions">
                    <el-button
                      type="primary"
                      round
                      size="large"
                      :loading="msg.confirmation.state === 'confirming'"
                      :disabled="msg.confirmation.state !== 'pending'"
                      @click="handleConfirm(msg)"
                    >
                      {{ confirmButtonText(msg.confirmation) }}
                    </el-button>
                    <el-button
                      round
                      size="large"
                      :disabled="msg.confirmation.state !== 'pending'"
                      @click="cancelConfirmation(msg)"
                    >
                      {{ cancelButtonText(msg.confirmation) }}
                    </el-button>
                  </div>
                </template>
              </div>
            </div>
          </div>
        </div>

        <div class="assistant-quick">
          <el-button
            v-for="question in quickQuestions"
            :key="question"
            round
            class="quick-btn"
            :disabled="sending"
            @click="send(question)"
          >
            {{ question }}
          </el-button>
        </div>

        <div class="assistant-input">
          <el-input
            v-model="input"
            type="textarea"
            :rows="2"
            :maxlength="MAX_INPUT_CHARS"
            show-word-limit
            resize="none"
            placeholder="请在这里输入您的问题"
            @keydown.enter.exact.prevent="send()"
          />
          <div class="assistant-buttons">
            <el-tooltip :content="voiceTip" placement="top">
              <span class="voice-btn-wrap" :class="{ 'is-listening': listening }">
                <el-button
                  :type="listening ? 'danger' : 'default'"
                  round
                  size="large"
                  :disabled="!voiceSupported || sending"
                  :title="voiceTip"
                  :aria-label="voiceTip"
                  @click="toggleVoice"
                >
                  <el-icon><Microphone /></el-icon>
                  <span>{{ listening ? '停止语音' : '语音输入' }}</span>
                </el-button>
              </span>
            </el-tooltip>
            <el-button v-if="sending" type="danger" round size="large" title="停止生成" aria-label="停止生成" @click="stop">
              停止
            </el-button>
            <el-button
              type="primary"
              round
              size="large"
              title="发送消息"
              aria-label="发送消息"
              :disabled="sending || !input.trim()"
              @click="send()"
            >
              发送
            </el-button>
          </div>
        </div>

        <div class="assistant-note">内容由 AI 生成，请核对后确认</div>

        <template v-if="!isMobile && !maximized">
          <div
            class="resize-handle handle-e"
            role="separator"
            aria-label="拖动调整宽度"
            title="拖动调整宽度"
            @pointerdown="onResizePointerDown($event, 'e')"
            @pointermove="onResizePointerMove"
            @pointerup="onResizePointerUp"
            @pointercancel="onResizePointerUp"
          ></div>
          <div
            class="resize-handle handle-s"
            role="separator"
            aria-label="拖动调整高度"
            title="拖动调整高度"
            @pointerdown="onResizePointerDown($event, 's')"
            @pointermove="onResizePointerMove"
            @pointerup="onResizePointerUp"
            @pointercancel="onResizePointerUp"
          ></div>
          <div
            class="resize-handle handle-se"
            role="separator"
            aria-label="拖动调整宽高"
            title="拖动调整宽高"
            @pointerdown="onResizePointerDown($event, 'se')"
            @pointermove="onResizePointerMove"
            @pointerup="onResizePointerUp"
            @pointercancel="onResizePointerUp"
          ></div>
        </template>
      </section>
    </Teleport>
  </div>
</template>

<style scoped>
.assistant-fab {
  position: fixed;
  right: 28px;
  bottom: 28px;
  z-index: 2000;
  height: 58px;
  padding: 0 24px;
  font-size: 18px;
  font-weight: 600;
  color: #fff;
  background: linear-gradient(135deg, #3b8cff 0%, #1f6fe5 100%);
  border: none;
  box-shadow: 0 10px 24px rgba(31, 111, 229, 0.35);
  transition: transform 0.16s ease, box-shadow 0.16s ease;
}

.assistant-fab:hover {
  transform: translateY(-2px);
  box-shadow: 0 14px 30px rgba(31, 111, 229, 0.42);
}

.assistant-fab:active {
  transform: translateY(0) scale(0.98);
}

.assistant-fab:focus-visible {
  outline: 3px solid rgba(64, 158, 255, 0.35);
  outline-offset: 2px;
}

.assistant-panel {
  position: fixed;
  z-index: 2100;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  box-sizing: border-box;
  color: #303133;
  font-size: 16px;
  background: #f7f9fc;
  border: 1px solid #d9e7f7;
  border-radius: 20px;
  box-shadow: 0 20px 56px rgba(31, 95, 168, 0.24);
}

.assistant-panel *,
.assistant-panel *::before,
.assistant-panel *::after {
  box-sizing: border-box;
}

.assistant-panel.is-dragging,
.assistant-panel.is-resizing {
  user-select: none;
}

.assistant-panel.is-maximized {
  box-shadow: 0 22px 64px rgba(31, 95, 168, 0.28);
}

.assistant-header {
  flex: 0 0 auto;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  min-height: 64px;
  padding: 10px 12px 10px 14px;
  background: linear-gradient(135deg, #e3f0ff 0%, #f3f9ff 100%);
  border-bottom: 1px solid #d8e7f8;
  user-select: none;
}

.assistant-header.is-draggable {
  cursor: grab;
  touch-action: none;
}

.assistant-panel.is-dragging .assistant-header {
  cursor: grabbing;
}

.assistant-title {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.title-icon {
  flex: 0 0 auto;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 40px;
  height: 40px;
  color: #fff;
  background: linear-gradient(135deg, #4a96ff 0%, #1f6fe5 100%);
  border-radius: 14px;
  box-shadow: 0 4px 12px rgba(31, 111, 229, 0.25);
}

.title-text {
  display: flex;
  flex-direction: column;
  min-width: 0;
  line-height: 1.25;
}

.title-main {
  font-size: 19px;
  font-weight: 700;
  color: #16447c;
  white-space: nowrap;
}

.title-status {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  margin-top: 2px;
  font-size: 12px;
  color: #4f7b4f;
}

.online-dot {
  display: inline-block;
  width: 8px;
  height: 8px;
  background: #43b96b;
  border-radius: 50%;
  box-shadow: 0 0 0 3px rgba(67, 185, 107, 0.16);
}

.assistant-actions {
  flex: 0 0 auto;
  display: flex;
  align-items: center;
  gap: 6px;
  cursor: default;
}

.assistant-actions :deep(.el-button) {
  cursor: pointer;
  touch-action: auto;
}

.header-btn {
  min-height: 36px;
  font-size: 14px;
  color: #245c9c;
  background: rgba(255, 255, 255, 0.86);
  border-color: #c7ddf5;
}

.header-btn:hover {
  color: #16447c;
  background: #ffffff;
  border-color: #9cc4f0;
}

.header-btn.text-btn {
  padding: 0 12px;
}

.header-btn.icon-btn {
  width: 36px;
  padding: 0;
}

.header-btn.close-btn:hover {
  color: #d94848;
  border-color: #f2b8b8;
  background: #fff5f5;
}

.assistant-messages {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  overscroll-behavior: contain;
  padding: 16px 14px;
  display: flex;
  flex-direction: column;
  gap: 14px;
  background: #f7f9fc;
  scrollbar-width: thin;
  scrollbar-color: #c8dbef transparent;
}

.assistant-messages::-webkit-scrollbar {
  width: 8px;
}

.assistant-messages::-webkit-scrollbar-thumb {
  background: #c8dbef;
  border-radius: 999px;
}

.assistant-messages::-webkit-scrollbar-track {
  background: transparent;
}

.assistant-empty {
  padding: 18px;
  line-height: 1.9;
  color: #4a5568;
  font-size: 16px;
  background: #ffffff;
  border: 1px solid #e3edf8;
  border-radius: 16px;
  box-shadow: 0 4px 14px rgba(31, 95, 168, 0.05);
}

.assistant-empty p {
  margin: 0 0 8px;
}

.assistant-empty p:last-child {
  margin-bottom: 0;
}

.message-row {
  display: flex;
}

.message-row.is-user {
  justify-content: flex-end;
}

.message-row.is-assistant {
  justify-content: flex-start;
}

.message-bubble {
  max-width: 88%;
  padding: 12px 15px;
  border-radius: 18px;
  font-size: 16px;
  line-height: 1.75;
  word-break: break-word;
}

.is-user .message-bubble {
  color: #fff;
  background: linear-gradient(135deg, #3b8cff 0%, #1f6fe5 100%);
  border-bottom-right-radius: 5px;
  box-shadow: 0 6px 16px rgba(31, 111, 229, 0.2);
}

.is-assistant .message-bubble {
  color: #303133;
  background: #ffffff;
  border: 1px solid #e3edf8;
  border-bottom-left-radius: 5px;
  box-shadow: 0 4px 14px rgba(31, 95, 168, 0.06);
}

.message-text {
  white-space: pre-wrap;
}

.typing-indicator {
  display: flex;
  align-items: center;
  gap: 6px;
  color: #6b7c93;
  font-size: 15px;
  line-height: 1.6;
}

.typing-dot {
  width: 7px;
  height: 7px;
  background: #5b9cf0;
  border-radius: 50%;
  animation: typing-bounce 1.1s infinite ease-in-out;
}

.typing-dot:nth-child(2) {
  animation-delay: 0.15s;
}

.typing-dot:nth-child(3) {
  animation-delay: 0.3s;
}

.typing-text {
  margin-left: 4px;
}

@keyframes typing-bounce {
  0%,
  80%,
  100% {
    transform: translateY(0);
    opacity: 0.45;
  }
  40% {
    transform: translateY(-4px);
    opacity: 1;
  }
}

.tool-list {
  margin-top: 10px;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 6px;
}

.tool-item {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 4px 11px;
  font-size: 14px;
  line-height: 1.6;
  color: #365b85;
  background: #eef6ff;
  border: 1px solid #d2e5fb;
  border-radius: 999px;
}

.message-error {
  display: flex;
  align-items: flex-start;
  gap: 6px;
  margin-top: 10px;
  padding: 8px 10px;
  color: #c45656;
  font-size: 15px;
  line-height: 1.6;
  background: #fff3f3;
  border: 1px solid #ffd9d9;
  border-radius: 12px;
}

.confirm-card {
  margin-top: 12px;
  padding: 14px;
  border-radius: 16px;
  background: #ffffff;
  border: 1px solid #bcd9ff;
  box-shadow: 0 4px 14px rgba(52, 120, 200, 0.08);
}

.confirm-title {
  margin-bottom: 8px;
  font-size: 17px;
  font-weight: 700;
  color: #16447c;
}

.confirm-row {
  display: flex;
  gap: 4px;
  font-size: 15px;
  line-height: 1.8;
  color: #39475a;
}

.confirm-label {
  flex: 0 0 68px;
  color: #77869a;
}

.confirm-changes {
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px dashed #d8e3f0;
}

.confirm-subtitle {
  margin-bottom: 4px;
  font-size: 15px;
  font-weight: 600;
  color: #4f6078;
}

.confirm-change {
  font-size: 15px;
  line-height: 1.8;
  word-break: break-word;
}

.confirm-change-field {
  color: #77869a;
}

.change-before {
  color: #8a97a8;
  text-decoration: line-through;
}

.change-arrow {
  margin: 0 4px;
  color: #8a97a8;
}

.change-after {
  color: #1f4f86;
  font-weight: 600;
}

.confirm-success {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 10px;
  font-size: 17px;
  font-weight: 600;
  color: #2f8f4e;
  line-height: 1.6;
  background: #f0faf2;
  border: 1px solid #b7e4c7;
  border-radius: 12px;
}

.confirm-tip {
  margin-top: 8px;
  font-size: 15px;
  color: #77869a;
}

.confirm-error {
  margin-top: 8px;
  padding: 8px 10px;
  font-size: 15px;
  color: #c45656;
  line-height: 1.6;
  background: #fff3f3;
  border: 1px solid #ffd9d9;
  border-radius: 12px;
}

.confirm-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 12px;
}

.confirm-actions :deep(.el-button) {
  min-height: 44px;
  font-size: 16px;
}

.confirm-actions :deep(.el-button--primary) {
  font-weight: 600;
  box-shadow: 0 6px 14px rgba(64, 158, 255, 0.22);
}

.assistant-quick {
  flex: 0 0 auto;
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  padding: 10px 14px 6px;
  background: #ffffff;
  border-top: 1px solid #e6eef8;
}

.quick-btn {
  min-height: 40px;
  padding: 0 14px;
  font-size: 14px;
  color: #245c9c;
  background: #f2f8ff;
  border-color: #cfe2fa;
  border-radius: 999px;
}

.quick-btn:hover {
  color: #16447c;
  background: #e7f2ff;
  border-color: #a9cbf2;
}

.assistant-input {
  flex: 0 0 auto;
  padding: 8px 14px 0;
  background: #ffffff;
}

.assistant-input :deep(.el-textarea__inner) {
  padding: 10px 12px;
  font-size: 16px;
  line-height: 1.6;
  color: #303133;
  background: #f8fbff;
  border-radius: 14px;
  box-shadow: 0 0 0 1px #d6e6f8 inset;
}

.assistant-input :deep(.el-textarea__inner:focus) {
  box-shadow: 0 0 0 2px #8fc3ff inset;
}

.assistant-buttons {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 8px;
  padding-bottom: 4px;
}

.assistant-buttons :deep(.el-button) {
  min-height: 44px;
  min-width: 84px;
  padding: 0 14px;
  font-size: 15px;
}

.voice-btn-wrap {
  display: inline-flex;
  margin-right: auto;
}

.voice-btn-wrap.is-listening :deep(.el-button) {
  animation: voice-pulse 1.1s ease-in-out infinite;
}

@keyframes voice-pulse {
  0% {
    box-shadow: 0 0 0 0 rgba(245, 108, 108, 0.5);
  }
  70% {
    box-shadow: 0 0 0 8px rgba(245, 108, 108, 0);
  }
  100% {
    box-shadow: 0 0 0 0 rgba(245, 108, 108, 0);
  }
}

.assistant-note {
  flex: 0 0 auto;
  padding: 6px 14px 8px;
  text-align: center;
  font-size: 13px;
  color: #8492a6;
  background: #ffffff;
}

.resize-handle {
  position: absolute;
  z-index: 8;
  touch-action: none;
}

.handle-e {
  top: 66px;
  right: 0;
  bottom: 18px;
  width: 8px;
  cursor: ew-resize;
}

.handle-s {
  left: 18px;
  right: 18px;
  bottom: 0;
  height: 8px;
  cursor: ns-resize;
}

.handle-se {
  right: 0;
  bottom: 0;
  z-index: 9;
  width: 20px;
  height: 20px;
  cursor: nwse-resize;
}

.handle-se::after {
  content: '';
  position: absolute;
  right: 4px;
  bottom: 4px;
  width: 10px;
  height: 10px;
  border-right: 2px solid #8fb3d9;
  border-bottom: 2px solid #8fb3d9;
  border-radius: 0 0 4px 0;
}

.assistant-panel.is-mobile {
  border: none;
  border-radius: 0;
  box-shadow: none;
}

.assistant-panel.is-mobile .assistant-header {
  padding-top: calc(10px + env(safe-area-inset-top));
  border-radius: 0;
}

.assistant-panel.is-mobile .assistant-messages {
  padding: 12px 10px;
}

.assistant-panel.is-mobile .message-bubble {
  max-width: 92%;
}

.assistant-panel.is-mobile .assistant-quick {
  flex-wrap: nowrap;
  overflow-x: auto;
  -webkit-overflow-scrolling: touch;
}

.assistant-panel.is-mobile .quick-btn {
  flex: 0 0 auto;
}

.assistant-panel.is-mobile .assistant-note {
  padding-bottom: calc(8px + env(safe-area-inset-bottom));
}

@media (max-width: 767px) {
  .title-main {
    font-size: 17px;
  }

  .assistant-header {
    min-height: 58px;
    padding-left: 10px;
    padding-right: 10px;
    gap: 6px;
  }

  .header-btn.text-btn {
    padding: 0 8px;
    font-size: 13px;
  }

  .header-btn.icon-btn {
    width: 32px;
    min-height: 32px;
  }

  .assistant-actions {
    gap: 4px;
  }
}
</style>
