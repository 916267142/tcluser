class UnionFind:
    def __init__(self):
        # Use a dictionary to store each node's parent and rank
        self.parent = {}
        self.rank = {}

    def find(self, x):
        # Initialize node x if it does not exist in parent
        if x not in self.parent:
            self.parent[x] = x
            self.rank[x] = 0
        # Find the root node and perform path compression
        if self.parent[x] != x:
            self.parent[x] = self.find(self.parent[x])  # Recursively find and compress the path
        return self.parent[x]

    def union(self, x, y):
        # Merge the sets to which nodes x and y belong
        rootX = self.find(x)
        rootY = self.find(y)

        # If both nodes are already in the same set, no need to merge
        if rootX == rootY:
            return False

        # Union by rank: attach the tree with smaller rank to the root with higher rank
        if self.rank[rootX] < self.rank[rootY]:
            self.parent[rootX] = rootY
        elif self.rank[rootX] > self.rank[rootY]:
            self.parent[rootY] = rootX
        else:
            self.parent[rootY] = rootX
            self.rank[rootX] += 1  # If ranks are the same, increase the rank of the root

        return True

    def connected(self, x, y):
        # Check if nodes x and y are in the same set
        return self.find(x) == self.find(y)
