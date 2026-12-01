import logging

from core.core_process import CoreProcess
from core.core_runner import CoreRunner
from util.parameters import Parameters
from util.time_measure import TimeMeasure

class Experiment:
    @staticmethod
    def run(argparse):
        parser = argparse.ArgumentParser()
        parser.add_argument('path', help='the path of properties', type=str)
        parser.add_argument('--expr', choices=['reachability', 'properties', 'threshold', 'optimization', 'topology'],
                            default='reachability', help='the type of experiment')
        args = parser.parse_args()
        Parameters.work_path = args.path

        if args.expr == 'reachability':
            Experiment.experiment_reachability(True)
        elif args.expr == 'properties':
            Experiment.experiment_all_property()
        elif args.expr == 'threshold':
            Experiment.experiment_reachability(False)
        elif args.expr == 'optimization':
            Experiment.experiment_optimization()
        elif args.expr == 'topology':
            CoreProcess.generate_topology()


    # The basic running mode, it will only aggregate the reachability property
    @staticmethod
    def experiment_reachability(end):
        # set the environment parameters
        parser = CoreProcess.generate_parser()

        # run aggregation
        time_measure = TimeMeasure()
        time_measure.set_start_time()
        core_runner = CoreRunner(parser, 'r', '-')
        src_knee, dst_knee, min_inclusion_number, min_exclusion_number = core_runner.enumerate_running(end)
        times = time_measure.get_run_time_ms()
        
        core_runner.draw_matrix(src_knee, dst_knee)
        core_runner.print_spec(src_knee, dst_knee, Parameters.output_path + 'results_r_-')
        
        # output the aggregation analysis
        Experiment.__print(min_inclusion_number, min_exclusion_number, times, src_knee, dst_knee)
        

    # The basic running mode, it will aggregate all the properties.
    # Moreover, we can set the number of waypoints with 'Parameters.waypoints'
    @staticmethod
    def experiment_all_property():
        Parameters.waypoints = 3
        Parameters.policy_type = ['w', 'r', 'l']
        parser = CoreProcess.generate_parser()
        Parameters.logger.set_level(logging.INFO)

        res_inclusion_number = 0
        res_exclusion_number = 0
        # select all properties
        properties_list = [('r', '-'), ('l', '-')]
        for waypoint in parser.policy_list.selected_waypoints:
            properties_list.append(('w', waypoint))

        time_measure = TimeMeasure()
        time_measure.set_start_time()

        for property_type, specify in properties_list:
            Parameters.logger.info(f'****current property {property_type} {specify}****')
            core_runner = CoreRunner(parser, property_type, specify)
            src_t, dst_t, min_inclusion_number, min_exclusion_number = core_runner.enumerate_running(True)
            if min_exclusion_number + min_inclusion_number == 0:
                continue
            res_inclusion_number += min_inclusion_number
            res_exclusion_number += min_exclusion_number
            core_runner.print_spec(src_t, dst_t, Parameters.output_path + 'results_' + property_type + '_' + specify)

        times = time_measure.get_run_time_ms()
        Experiment.__print(res_inclusion_number, res_exclusion_number, times)

    @staticmethod
    def experiment_optimization():
        # set the environment parameters
        Parameters.disable_process_bar = True
        Parameters.draw_kneed = False
        parser = CoreProcess.generate_parser()

        # run aggregation
        time_measure = TimeMeasure()
        time_measure.set_start_time()
        core_runner = CoreRunner(parser, 'r', '-')
        times = time_measure.get_run_time_ms()

        Parameters.merge_group = False
        src_knee, dst_knee, min_inclusion_number, min_exclusion_number = core_runner.enumerate_running(True)
        core_runner.print_spec(src_knee, dst_knee, Parameters.output_path + 'results_r_-_noopt')
        Experiment.__print(min_inclusion_number, min_exclusion_number, times, src_knee, dst_knee)

        Parameters.merge_group = True
        src_knee, dst_knee, min_inclusion_number, min_exclusion_number = core_runner.enumerate_running(True)
        core_runner.print_spec(src_knee, dst_knee, Parameters.output_path + 'results_r_-')
        Experiment.__print(min_inclusion_number, min_exclusion_number, times, src_knee, dst_knee)


    @staticmethod
    def __print(inclusion, exclusion, times=None, src_knee=None, dst_knee=None):
        Parameters.logger.warning("---System Analysis---")
        if src_knee is not None:
            Parameters.logger.info("src threshold: " + str(src_knee))
        if dst_knee is not None:
            Parameters.logger.info("dst threshold: " + str(dst_knee))
        Parameters.logger.info("min inclusion: " + str(inclusion))
        Parameters.logger.info("min exclusion: " + str(exclusion))
        Parameters.logger.info("min total: " + str(inclusion + exclusion))
        if times is not None:
            Parameters.logger.info("time: " + str(times))
