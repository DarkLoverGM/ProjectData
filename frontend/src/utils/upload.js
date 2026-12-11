import { getDeviceId, DEVICE_HEADER } from "./deviceId";

// Dùng XHR thay cho fetch để lấy được tiến độ upload (AddVideo.js, Studio.js)
export const uploadWithProgress = (url, body, onProgress, method = "POST") =>
  new Promise((resolve, reject) => {
    const xhr = new XMLHttpRequest();
    xhr.open(method, url);
    xhr.withCredentials = true;
    // XHR không đi qua fetch đã bọc ở deviceId.js nên tự gắn device id
    const deviceId = getDeviceId();
    if (deviceId) xhr.setRequestHeader(DEVICE_HEADER, deviceId);
    xhr.upload.onprogress = (e) => {
      if (e.lengthComputable) onProgress(Math.round((e.loaded / e.total) * 100));
    };
    xhr.onload = () => {
      let data = {};
      try {
        data = JSON.parse(xhr.responseText);
      } catch {}
      resolve({ ok: xhr.status >= 200 && xhr.status < 300, status: xhr.status, data });
    };
    xhr.onerror = () => reject(new Error("Không kết nối được tới máy chủ."));
    xhr.send(body);
  });
