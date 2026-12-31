// The factory controller app's own interface; names and order must match it.
package com.hc.maincontroller;

import com.hc.maincontroller.IMyAidlCallBack;

interface MainControllerInterface {
    void SendCanData(in byte[] data);
    void registerListener(IMyAidlCallBack callback);
    void unRegisterListener(IMyAidlCallBack callback);
    void doInBackGround();
}
