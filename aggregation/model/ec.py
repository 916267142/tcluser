
class ECs:
    def __init__(self):
        self.values = set()
        self.ecs = set()

    def add_ec(self, first, last):
        self.values.add(first)
        self.values.add(last + 1)

    def get_ecs(self):
        self.ecs.clear()
        self.values = sorted(self.values)
        first = True
        last_value = 0
        for value in self.values:
            if first:
                first = False
                last_value = value
            else:
                self.ecs.add((last_value, value - 1))
                last_value = value
        return self.ecs
