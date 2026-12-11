package com.antonchuraev.homesearchchecklist.feature.user.data.device

// Same value as the wasm app: the server and analytics see one "web" platform for both web clients.
actual fun getPlatformName(): String = "web"
