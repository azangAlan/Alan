import axios from 'axios'

const BASE_URL = '/api'

// ========== AI对话相关==========

export function chat(data) {
    return axios.post(`${BASE_URL}/chat/send`, data)
}

// 流式聊天（SSE），返回 fetch Response 供调用方按流读取
export function chatStream(data) {
    return fetch(`${BASE_URL}/chat/stream`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(data)
    })
}

// 删除指定会话（同时清后台 MongoDB 数据）
export function deleteConversation(data) {
    return axios.post(`${BASE_URL}/chat/delete`, data)
}

export function optimize(data) {
    return axios.post(`${BASE_URL}/chat/optimizeresume`, data)
}

export function matchjob(data) {
    return axios.post(`${BASE_URL}/chat/matchjob`, data)
}