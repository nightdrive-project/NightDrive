// The factory controller app's own interface; names and order must match it.
package com.hc.maincontroller;

interface IMyAidlCallBack {
    void updateDate(in byte[] data);
}
