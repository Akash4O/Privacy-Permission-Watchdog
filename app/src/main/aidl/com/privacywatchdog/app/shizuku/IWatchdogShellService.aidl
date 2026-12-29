package com.privacywatchdog.app.shizuku;

interface IWatchdogShellService {
    void destroy() = 16777114;
    String dumpsysAppOps(String op) = 1;
    String dumpsysActivityProcesses() = 2;
    String setAppOpMode(String packageName, String op, String mode) = 3;
    String setStandbyBucket(String packageName, String bucket) = 4;
}
