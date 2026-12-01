from itertools import product


class PrecisionRecall:
    def __init__(self):
        self.true_positive = 0
        self.true_negative = 0
        self.false_positive = 0
        self.false_negative = 0

    def clear(self):
        self.true_positive = 0
        self.true_negative = 0
        self.false_positive = 0
        self.false_negative = 0

    def add_true_positive(self, number = None):
        if number is not None:
            self.true_positive += number
        else:
            self.true_positive += 1

    def add_false_positive(self, number = None):
        if number is not None:
            self.false_positive += number
        else:
            self.false_positive += 1

    def add_false_negative(self, number = None):
        if number is not None:
            self.false_negative += number
        else:
            self.false_negative += 1

    def get_recall(self):
        if self.true_positive + self.false_negative == 0:
            return 0
        return format(self.true_positive / (self.true_positive + self.false_negative) * 100, '.3f')

    def get_precision(self):
        if self.true_positive + self.false_positive == 0:
            return 0
        return format(self.true_positive / (self.true_positive + self.false_positive) * 100, '.3f')

    def get_accuracy(self):
        return format((self.true_positive + self.true_negative) / (self.true_positive + self.false_positive + self.false_negative + self.true_negative) * 100, '.3f')

    def get_f1score(self):
        if (float(self.get_precision()) + float(self.get_recall())) == 0:
            return 0
        return format(2 * (float(self.get_precision()) * float(self.get_recall())) / (float(self.get_precision()) + float(self.get_recall())), '.3f')

class StatisticsOperator:
    def __init__(self):
        self.precision_recall = PrecisionRecall()


    def update_raw_properties(self, file_path):
        with open(file_path, 'r') as reader:
            lines = reader.readlines()
            for _ in lines:
                self.precision_recall.add_true_positive()


    def get_exception(self, subnet_matrix_factory=None, group_matrix_factory=None):
        if subnet_matrix_factory is not None and group_matrix_factory is not None:
            self.update(subnet_matrix_factory, group_matrix_factory)
        return self.precision_recall.false_negative + self.precision_recall.false_positive


    def update(self, subnet_matrix_factory, group_matrix_factory):
        for src_group, dst_group in product(group_matrix_factory.get_row(), group_matrix_factory.get_col()):
            if not group_matrix_factory.check(src_group, dst_group):
                continue
            group_meta_values = group_matrix_factory.get(src_group, dst_group)
            for src_subnet, dst_subnet in product(src_group.groups, dst_group.groups):
                if subnet_matrix_factory.check(src_subnet, dst_subnet):
                    subnet_meta_values = subnet_matrix_factory.get(src_subnet, dst_subnet)
                    for subnet_meta_value in group_meta_values.meta_values:
                        if subnet_meta_value not in subnet_meta_values.meta_values:
                            self.precision_recall.add_false_positive()
                        else:
                            self.precision_recall.add_true_positive()
                    for subnet_meta_value in subnet_meta_values.meta_values:
                        if subnet_meta_value not in group_meta_values.meta_values:
                            self.precision_recall.add_false_negative()
                else:
                    for _ in group_meta_values.meta_values:
                        self.precision_recall.add_false_positive()
        # print(self.precision_recall.true_positive, self.precision_recall.false_negative, self.precision_recall.false_positive)
        # print(self.precision_recall.get_precision(), self.precision_recall.get_recall(), self.precision_recall.get_f1score())

    def get_precision(self):
        return self.precision_recall.get_precision()

    def get_recall(self):
        return self.precision_recall.get_recall()

    def get_f1score(self):
        return self.precision_recall.get_f1score()

    def clear(self):
        self.precision_recall.clear()