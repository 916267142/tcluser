import time

class TimeMeasure:
    def __init__(self):
        self.start = 0
        self.end = 0

    def set_start_time(self):
        self.start = time.perf_counter()

    def set_end_time(self):
        self.end = time.perf_counter()

    def get_run_time_ms(self):
        self.set_end_time()
        runtime = (self.end - self.start) * 1_000
        return runtime

    def get_run_time_accum_ms(self, runtime_accum):
        self.set_end_time()
        runtime = (self.end - self.start) * 1_000
        runtime_accum += runtime
        self.set_start_time()
        return runtime_accum

    def get_run_time(self):
        self.set_end_time()
        runtime = self.end - self.start
        return runtime

    def get_run_time_accum(self, runtime_accum):
        self.set_end_time()
        runtime = self.end - self.start
        runtime_accum += runtime
        self.set_start_time()
        return runtime_accum
