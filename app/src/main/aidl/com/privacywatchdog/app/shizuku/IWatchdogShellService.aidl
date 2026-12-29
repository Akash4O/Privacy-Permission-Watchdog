package com.privacywatchdog.app.shizuku;

interface IWatchdogShellService {
    void destroy() = 16777114;
    String dumpsysAppOps(String op);
    String dumpsysActivityProcesses();
    String setAppOpMode(String packageName, String op, String mode);
    String setStandbyBucket(String packageName, String bucket);
}
