import axios from 'axios'

const BASE_URL = '/api'

// ========== 用户相关 ==========
export function login(data) {
  return axios.post(`${BASE_URL}/user/login`, data)
}

export function register(data) {
  return axios.post(`${BASE_URL}/user/register`, data)
}

export function getUserList() {
  return axios.get(`${BASE_URL}/user/getUser`)
}

export function findUser(params) {
  return axios.get(`${BASE_URL}/user/findUser`, { params })
}

export function addUser(params) {
  return axios.get(`${BASE_URL}/user/addUser`, { params })
}

export function updateUser(params) {
  return axios.get(`${BASE_URL}/user/updateUser`, { params })
}

export function deleteUser(id) {
  return axios.get(`${BASE_URL}/user/deleteUser`, { params: { id } })
}
