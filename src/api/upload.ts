import request, { type ApiResponse } from '@/utils/request'

export async function uploadFile(file: File, biz = 'cover') {
  const form = new FormData()
  form.append('file', file)
  form.append('biz', biz)
  const res = await request.post<any, { data: ApiResponse<{ url: string }> }>('/upload', form, {
    headers: { 'Content-Type': 'multipart/form-data' },
  })
  return res.data
}
