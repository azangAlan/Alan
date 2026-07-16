import axios from 'axios'

const BASE_URL = '/api'

// ========== AI对话相关==========

export function chat(data) {
    return axios.post(`${BASE_URL}/chat/send`, data)
}

export function optimize(data) {
    return axios.post(`${BASE_URL}/chat/optimizeresume`, data)
}

export function matchjob(data) {
    return axios.post(`${BASE_URL}/chat/matchjob`, data)
}