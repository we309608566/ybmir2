package com.mir.mobile.input
class RunWalkToggle(initiallyRunning:Boolean=false){var running=initiallyRunning;private set;fun toggle(){running=!running};fun set(value:Boolean){running=value}}