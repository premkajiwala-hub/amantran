package com.amantran.app;

import android.os.Bundle;

import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(AmantranPlugin.class);
        super.onCreate(savedInstanceState);
    }
}
