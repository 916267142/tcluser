#!/usr/bin/env python
import os
from distutils.core import setup


def read(file_name):
    open(os.path.join(os.path.dirname(__file__), file_name)).read()
    setup(
        name="Aggregation",
        version="0.1",
        description="Automatic Network Specification Learning",
        author="Charlie && SiSi Wen",
        author_email="916267142@qq.com",
        install_requires=[
            'networkx==2.2',
            'pandas==0.24.2',
            'plotly==4.14.3',
        ],
    )
