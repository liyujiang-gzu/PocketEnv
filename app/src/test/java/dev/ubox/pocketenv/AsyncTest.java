package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import android.app.Activity;
import android.os.Looper;

import dev.ubox.pocketenv.util.Async;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** Async 的线程池与生命周期保护：销毁后不再回调，存活时仍能回主线程。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class AsyncTest {

  @Test
  public void 存活时回到主线程回调() throws Exception {
    ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
    AtomicReference<String> value = new AtomicReference<>();
    Future<?> future = Async.run(controller.get(), "async-test",
        () -> "ok", value::set, error -> { });
    future.get(2, TimeUnit.SECONDS);
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    assertEquals("ok", value.get());
  }

  @Test
  public void 销毁后丢弃回调() throws Exception {
    ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
    CountDownLatch release = new CountDownLatch(1);
    AtomicBoolean called = new AtomicBoolean();
    Future<?> future = Async.run(controller.get(), "async-test",
        () -> {
          release.await();
          return "ok";
        },
        value -> called.set(true),
        error -> called.set(true));
    controller.destroy();
    release.countDown();
    future.get(2, TimeUnit.SECONDS);
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    assertFalse(called.get());
  }
}
