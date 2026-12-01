from core.statistics_operator import StatisticsOperator


class Parameters:
    # the aggregation method
    is_hierarchy_method = True
    # threshold when compare two line. value > 1 mean different number, value < 1 mean different ratio
    diff_threshold = 200
    src_threshold=diff_threshold
    dst_threshold=diff_threshold
    # coefficient of the tolerance value
    tolerance_factor = 1
    # give the choice to display limit mf view. e.g, the policies have the mf3 tolerance, but we want to have only mf1 view
    max_tolerance = 3
    # choose to whether filter the prefix 31 and 32. e.g. 200.1.12.22/31 because these usually is used to connect instead of host
    filter_prefix_32 = True
    # whether merge src and dst group
    merge_group = True
    # whether draw the lines
    draw_line = True
    # whether show the process bar
    disable_process_bar = False
    # The original property files have a lot of unreal properties, like the prefixes is equal to 31 or 32
    # These prefixes is often used to connect two port.
    # Moreover, we select five waypoints, instead of all waypoints.
    # If the flag is true, it means that the system will process the original files and generate the processed file in 'aggregation/'.
    # If the flag is false, it means that the system will read the processed files that is stored in 'aggregation/'.
    original_files = True
    # the number of waypoints
    waypoints = 5
    # draw kneed graph
    draw_kneed = True

    # the path of input files
    work_path = None
    policy_path = None
    topology_path = None
    policy_type = ['r']

    # the path of output files
    output_path = None
    processed_properties_txt = None
    aggregation_properties_json = None
    pre_aggregation_matrix_path = None
    post_aggregation_matrix_path = None
    topology_visualization_path = None

    # the system logger
    logger = None

    statistics_operator = StatisticsOperator()
