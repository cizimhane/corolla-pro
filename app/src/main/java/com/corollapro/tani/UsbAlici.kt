package com.corollapro.tani

import android.app.Activity
import android.os.Bundle

/** OBD kablosu takildiginda Android'in verdigi kalici USB iznini alir ve hicbir sey gostermeden kapanir. */
class UsbAlici : Activity() {
    override fun onCreate(b: Bundle?) { super.onCreate(b); Obd.kendiliginden(this); finish() }
}
