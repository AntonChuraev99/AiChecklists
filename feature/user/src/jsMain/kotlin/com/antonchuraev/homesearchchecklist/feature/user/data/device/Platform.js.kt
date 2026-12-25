package com.antonchuraev.homesearchchecklist.feature.user.data.device

// Same value as the former Compose/wasm web app: the server and analytics see one "web" platform across both web clients.
actual fun getPlatformName(): String = "web"
