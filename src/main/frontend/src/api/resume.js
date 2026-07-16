import axios from 'axios'

const BASE_URL = '/api'

// ========== 简历相关 ==========
export function addResume(data) {
  return axios.post(`${BASE_URL}/resume/add`, data)
}

export function updateResume(data) {
  return axios.post(`${BASE_URL}/resume/update`, data)
}

export function deleteResume(id) {
  return axios.post(`${BASE_URL}/resume/delete`, null, { params: { id } })
}

export function listResumeByUser(userId) {
  return axios.get(`${BASE_URL}/resume/listByUser`, { params: { userId } })
}

export function listAllResume() {
  return axios.get(`${BASE_URL}/resume/list`)
}

// ========== 简历图片 / PPT 文件（存 MongoDB）==========
// 保存：data 为文件内容的 base64（不含 data: 前缀）
export function saveResumeFile(data) {
  return axios.post(`${BASE_URL}/resume/file/save`, data)
}
// 获取单个文件：返回 { fileName, fileType, data(base64) }
export function getResumeFile(params) {
  return axios.get(`${BASE_URL}/resume/file/get`, { params })
}
// 列出某简历已生成的文件类型：返回 [{ fileType, fileName }]
export function listResumeFiles(params) {
  return axios.get(`${BASE_URL}/resume/file/list`, { params })
}
