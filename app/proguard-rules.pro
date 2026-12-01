# 自定义 View 由 XML 反射实例化，必须逐类保留构造器
-keep public class com.xiaoeyv.chargex.ChartView {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}
-keep public class com.xiaoeyv.chargex.MeterView {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}
-keep public class com.xiaoeyv.chargex.PowerRingView {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}

# Manifest 实例化的 Application
-keep public class com.xiaoeyv.chargex.ChargeXApp {
    public <init>();
}
