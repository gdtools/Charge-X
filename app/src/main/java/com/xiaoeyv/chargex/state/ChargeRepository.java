package com.xiaoeyv.chargex.state;

import com.xiaoeyv.chargex.DeviceInfo;
import com.xiaoeyv.chargex.Reading;
import com.xiaoeyv.chargex.SampleRing;

/** 采样状态唯一所有者：最新帧、环形缓冲、运行状态与设备信息。 */
public final class ChargeRepository {

    private final SampleRing ring = new SampleRing();
    private volatile Reading latest = new Reading();
    private volatile boolean running;
    private volatile String source = "-";
    private volatile String sourcePath = "-";
    private volatile DeviceInfo device = new DeviceInfo();

    public SampleRing ring() {
        return ring;
    }

    /** 返回副本，避免 UI 误改采样线程复用的对象。 */
    public Reading latest() {
        Reading copy = new Reading();
        copy.copyFrom(latest);
        return copy;
    }

    /** 主线程发布：Service 传入的快照已复制，这里再保底复制一次。 */
    public void publish(Reading snap) {
        Reading copy = new Reading();
        copy.copyFrom(snap);
        latest = copy;
        ring.add(copy.timeMs, copy.volt, copy.amp, copy.tempC, copy.status, copy.level);
        source = copy.sysfs ? "sysfs" : "BatteryManager";
    }

    public boolean isRunning() {
        return running;
    }

    public void setRunning(boolean running) {
        this.running = running;
    }

    public String source() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String sourcePath() {
        return sourcePath;
    }

    public void setSourcePath(String sourcePath) {
        this.sourcePath = sourcePath;
    }

    public DeviceInfo device() {
        return device;
    }

    public void setDevice(DeviceInfo device) {
        this.device = device;
    }
}
