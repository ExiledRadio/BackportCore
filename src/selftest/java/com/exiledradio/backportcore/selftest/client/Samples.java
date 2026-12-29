package com.exiledradio.backportcore.selftest.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Where threads spend their time: their stacks, looked at every few milliseconds until it is stopped. */
public final class Samples implements Runnable {
    private final Map<String, Integer> self = new HashMap<String, Integer>();
    private final Map<String, Integer> within = new HashMap<String, Integer>();
    private final String[] names;
    private volatile boolean stop;
    private int all;
    private final Thread thread = new Thread(this, "Samples");

    /** @param names how the threads' names begin */
    public Samples(String... names) {
        this.names = names;
        this.thread.setDaemon(true);
        this.thread.start();
    }

    @Override
    public void run() {
        while (!this.stop) {
            for (Map.Entry<Thread, StackTraceElement[]> e : Thread.getAllStackTraces().entrySet()) {
                for (String n : this.names) {
                    if (e.getKey().getName().startsWith(n) && e.getKey().getState() == Thread.State.RUNNABLE) {
                        this.add(e.getValue());
                    }
                }
            }
            try {
                Thread.sleep(10L);
            } catch (InterruptedException ex) {
                return;
            }
        }
    }

    private void add(StackTraceElement[] stack) {
        if (stack.length == 0) {
            return;
        }
        this.all++;
        Set<String> seen = new HashSet<String>();
        for (int i = 0; i < stack.length; i++) {
            String c = stack[i].getClassName();
            String at = c.substring(c.lastIndexOf('.') + 1) + "." + stack[i].getMethodName();
            if (i == 0) {
                this.self.merge(at, 1, Integer::sum);
            }
            if (seen.add(at)) {
                this.within.merge(at, 1, Integer::sum);
            }
        }
    }

    public String stop() {
        this.stop = true;
        return this.all + " samples; on top " + top(this.self, 25) + "; within " + top(this.within, 70);
    }

    private String top(Map<String, Integer> of, int n) {
        List<String> keys = new ArrayList<String>(of.keySet());
        keys.sort((a, b) -> of.get(b) - of.get(a));
        StringBuilder out = new StringBuilder();
        for (String k : keys.subList(0, Math.min(n, keys.size()))) {
            out.append(k).append(' ').append(of.get(k) * 100 / Math.max(1, this.all)).append("%, ");
        }
        return out.toString();
    }
}
