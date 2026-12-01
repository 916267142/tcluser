from util.parameters import Parameters


# MatrixFactory is the matrix object
# MetaValues are the elements within the matrix
# AxisValue is the matrix axis

# In the following, we have two types of matrix.
# One is the matrix before aggregation, with the subnet as the axis
# Another is the matrix after aggregation, with the group of subnets as the axis

class MetaValue:
    __annotations__ = {
        "type" : str,
        "specify" : str,
        "tolerance" : int
    }

    def __init__(self, policy):
        self.type = policy.policy_type
        self.specify = policy.specifies
        self.tolerance = int(policy.tolerance)

    def __hash__(self):
        return hash((self.type, self.specify, self.tolerance))

    def __eq__(self, other):
        if isinstance(other, MetaValue):
            return (self.type == other.type and
                    self.specify == other.specify and
                    self.tolerance == other.tolerance)
        return False

    def __str__(self):
        return '(' + self.type + ' ' + str(self.tolerance) + ' ' + self.specify + ')'

class MetaValues:
    def __init__(self):
        self.meta_values = set()

    def __hash__(self):
        return hash(tuple(sorted(hash(value) for value in self.meta_values)))

    def __eq__(self, other):
        if isinstance(other, MetaValues):
            return self.meta_values == other.meta_values
        return False

    def add(self, value):
        self.meta_values.add(value)

    def empty(self):
        return not self.meta_values

    def distance(self, other):
        self_values = set(self.meta_values)
        other_values = set(other.meta_values)
        # tolerance might be 0, but it still as a property
        distance = sum(
            (meta_value.tolerance + 1) * Parameters.tolerance_factor
            for meta_value in self_values.symmetric_difference(other_values)
        )
        return distance

    def number(self):
        return sum((meta.tolerance + 1) * Parameters.tolerance_factor for meta in self.meta_values)

    def one_element(self):
        return next(iter(self.meta_values), None)

    def __str__(self):
        return ''.join(str(meta_value) for meta_value in self.meta_values)

class SubnetAxisValue:
    __annotations__ = {
        "start" : int,
        "end" : int,
        "device" : str,
        "vrf": str,
        "port": str
    }

    def __init__(self, start, end, device, vrf, port):
        self.start = start
        self.end = end
        self.device = device
        self.vrf = vrf
        self.port = port

    def copy(self):
        return SubnetAxisValue(
            start=self.start,
            end=self.end,
            device=self.device,
            vrf=self.vrf,
            port=self.port
        )

    def __eq__(self, other):
        if not isinstance(other, SubnetAxisValue):
            return NotImplemented
        return (self.start == other.start and
                self.end == other.end and
                self.device == other.device and
                self.vrf == other.vrf and
                self.port == other.port)

    def __hash__(self):
        return hash((self.start, self.end, self.device, self.vrf, self.port))


class GroupAxisValue:
    def __init__(self, groups):
        self.groups = groups

    def __eq__(self, other):
        # Check if 'other' is an instance of GroupContainer
        if not isinstance(other, GroupAxisValue):
            return NotImplemented
        # Compare the groups
        return self.groups == other.groups

    def __hash__(self):
        # Convert groups list to a tuple for hashing
        return hash(tuple(self.groups))


class MatrixFactory:
    def __init__(self, matrix_operator=None):
        self.matrix_positive = {}
        self.matrix_reverse = {}
        self.row = []
        self.col = []

        if matrix_operator is not None:
            self.matrix_positive = matrix_operator.matrix_positive
            self.matrix_reverse = matrix_operator.matrix_reverse

    def add(self, row, col, value):
        # Helper function to add value to the matrix_positive
        def add_value(matrix, a, b, v):
            if a not in matrix:
                matrix[a] = {}
            if b not in matrix[a]:
                matrix[a][b] = MetaValues()
            matrix[a][b].add(v)

        # Add value to both matrix_positive and its reverse
        add_value(self.matrix_positive, row, col, value)
        add_value(self.matrix_reverse, col, row, value)
        if row not in self.row:
            self.row.append(row)
        if col not in self.col:
            self.col.append(col)

    def get_row(self):
        return self.row

    def get_col(self):
        return self.col

    def get(self, row, col):
        assert self.check(row, col)
        return self.matrix_positive[row][col]

    def check(self, row, col):
        return row in self.matrix_positive and col in self.matrix_positive[row]


class SubnetMatrixFactory(MatrixFactory):
    def __init__(self, matrix_operator=None):
        super().__init__(matrix_operator)

    @staticmethod
    def distance(matrix, x, y):
        difference_number = 0
        all_axes = set(matrix[x].keys()).union(matrix[y].keys())

        for axis in all_axes:
            vector_x = matrix[x].get(axis)
            vector_y = matrix[y].get(axis)

            if vector_x and vector_y:
                difference_number += vector_x.distance(vector_y)
            elif vector_x:
                difference_number += vector_x.number()
            elif vector_y:
                difference_number += vector_y.number()

        return difference_number

    @staticmethod
    def number(matrix, x):
        number = 0
        if x in matrix:
            for axis in set(matrix[x].keys()):
                vector_x = matrix[x].get(axis)
                number += vector_x.number()
        return number


class GroupMatrixFactory(MatrixFactory):
    def __init__(self, matrix_operator=None):
        super().__init__(matrix_operator)
