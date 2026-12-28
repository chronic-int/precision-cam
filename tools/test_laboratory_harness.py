import unittest
from run_android_laboratories import summarize, fixture_memory, observations, deadline_summary, ui_capture_allowed, stability_result, STABILITY_CASE, publication_profile, controlled_runtime, PACE_RELIEFS
import json
import re
from pathlib import Path


class LaboratoryHarnessTest(unittest.TestCase):
    @staticmethod
    def repetition(iteration,status,stalls=0,replacement=False):
        value={'iteration':iteration,'result':{'status':status},'native_faults':{'emulator_sensor_sync_timeouts':stalls,'hal_request_rejections':stalls}}
        return {**value,'replaces_iteration':iteration} if replacement else value

    def test_only_a_failure_with_a_recorded_emulator_stall_gets_one_replacement(self):
        from run_android_laboratories import replacement_allowed
        r=self.repetition
        self.assertTrue(replacement_allowed(r(1,'FAIL',1))); self.assertTrue(replacement_allowed(r(1,'BLOCKED',1)))
        for kept in [r(1,'PASS'),r(1,'PASS',1),r(1,'FAIL'),r(1,'BLOCKED'),r(1,'FAIL',1,replacement=True)]:
            self.assertFalse(replacement_allowed(kept))

    def test_replacement_decides_only_its_own_repetition(self):
        from run_android_laboratories import repetitions_passed
        r=self.repetition; ok=[r(2,'PASS'),r(3,'PASS')]
        self.assertTrue(repetitions_passed([r(1,'PASS')]+ok,3))
        self.assertTrue(repetitions_passed([r(1,'FAIL',1),r(1,'PASS',replacement=True)]+ok,3))
        self.assertFalse(repetitions_passed([r(1,'FAIL',1),r(1,'FAIL',1,replacement=True)]+ok,3))
        self.assertFalse(repetitions_passed([r(1,'FAIL',1)]+ok,3))
        self.assertFalse(repetitions_passed([r(1,'FAIL'),r(1,'PASS',replacement=True)]+ok,3))
        self.assertFalse(repetitions_passed(ok,3))

    def test_native_faults_are_counted_without_retaining_log_text(self):
        from run_android_laboratories import native_faults
        log=("E/EmulatedCamera_FakeCamera3( 1697): processCaptureRequest: Request 151: Sensor sync timed out after 10000 ms\n"
             "E/Camera3-Device( 1773): Camera 0: sendRequestsBatch: RequestThread: Unable to submit capture request 151 to HAL device: Function not implemented (-38)\n"
             "E/Other( 1): Sensor sync timed out\n")
        self.assertEqual({'emulator_sensor_sync_timeouts':1,'hal_request_rejections':1},native_faults(log))
        self.assertEqual({'emulator_sensor_sync_timeouts':0,'hal_request_rejections':0},native_faults(''))

    def test_failure_digest_explains_failures_and_deadlines_without_changing_status(self):
        from run_android_laboratories import failure_digest
        issue=[{'point':'NATIVE_ERROR','native_error_code':4}]
        failed={'status':'FAIL','tests':[{'test':'x','status':'FAIL','last_test_step':'portrait:video_bind','runtime_at_failure':{'preview':'ERROR','video_error':'NONE','binding_issues':issue}}]}
        digest=failure_digest(failed)
        self.assertEqual(('test failure','portrait:video_bind','ERROR',issue),(digest['reason'],digest['last_test_step'],digest['preview'],digest['binding_issues']))
        self.assertEqual('FAIL',failed['status']); self.assertEqual([],digest['also_failed'])
        failed['tests'].append({'test':'y','status':'FAIL','last_test_step':'landscape:resume'})
        self.assertEqual([('y','landscape:resume')],[(c['test'],c['last_test_step']) for c in failure_digest(failed)['also_failed']])
        blocked=failure_digest({'status':'BLOCKED','tests':[],'reason':'instrumentation deadline','last_test_step':'landscape:resume','last_inflight':{'class':'c','test':'slow'},'runtime_at_deadline':{'preview':'ACTIVE'}})
        self.assertEqual(('x',None,None,'slow'),(digest['case'],digest['inflight'],blocked['case'],blocked['inflight']))
        self.assertEqual(('instrumentation deadline','landscape:resume','ACTIVE'),(blocked['reason'],blocked['last_test_step'],blocked['preview']))

    def test_ui_steps_are_a_fixed_vocabulary(self):
        from run_android_laboratories import UI_STEP
        for good in ['portrait:layout','landscape:lab_enable','landscape:lab_overlay','landscape:lab_missing_negotiating','gallery:27']: self.assertTrue(UI_STEP.fullmatch(good))
        for bad in ['lab_enable','landscape:lab_enable\n','portrait:private text','portrait:lab','gallery:Tofo','landscape:lab_missing_x']: self.assertIsNone(UI_STEP.fullmatch(bad))

    def test_zoom_diagnostics_only_retain_bounded_numeric_aggregates(self):
        from run_android_laboratories import controlled_zoom
        latency=dict(samples=2,median_ms=1.0,p95_ms=3.0,worst_ms=3.0)
        value=dict(schema=1,active=True,input_events=301,coalesced_targets=300,submissions=1,superseded_completions=0,
                   expected_cancellations=0,failures=0,observations=1,input_to_command=latency,
                   command_to_zoom_state=latency,command_to_repeating_ack=latency,ui_callback_gaps=None,preview_result_gaps=dict(intervals=3,median_ms=33,p95_ms=40,worst_ms=40))
        self.assertEqual(value,controlled_zoom(json.dumps(value)))
        for bad in [dict(value,camera_id='private'),dict(value,schema=True),dict(value,input_events=-1),dict(value,input_to_command=dict(latency,samples=65)),dict(value,input_to_command=dict(latency,p95_ms=float('nan')))]:
            self.assertIsNone(controlled_zoom(json.dumps(bad)))

    def test_partial_evidence_checkpoint_is_never_a_pass_and_retains_failed_cases(self):
        import tempfile
        from pathlib import Path
        from run_android_laboratories import checkpoint_report
        report=dict(status='PASS',runs=[dict(result=dict(status='FAIL'))])
        with tempfile.TemporaryDirectory() as temp:
            path=Path(temp)/'report.json';checkpoint_report(report,path)
            stored=json.loads(path.read_text());self.assertFalse(stored['complete']);self.assertEqual('INCOMPLETE',stored['status'])
            self.assertEqual('FAIL',stored['runs'][0]['result']['status'])
            report['status']='FAIL';checkpoint_report(report,path,final=True)
            self.assertTrue(json.loads(path.read_text())['complete']);self.assertEqual('FAIL',json.loads(path.read_text())['status'])

    def test_failed_suite_can_retain_partial_virtual_images_but_pass_still_requires_all(self):
        import tempfile,struct
        from pathlib import Path
        from run_android_laboratories import collect_ui_images,SCREENSHOTS
        def pull(*parts):
            p=Path(parts[-1])
            if p.stem!=SCREENSHOTS[0]:raise RuntimeError('Authored missing-image fixture')
            # Header classifier fixture, not a real screenshot or decoded image.
            p.write_bytes(b'\x89PNG\r\n\x1a\n'+b'\0'*8+struct.pack('>II',100,200))
        with tempfile.TemporaryDirectory() as temp:
            images,missing=collect_ui_images(pull,'fixture',Path(temp),False)
            self.assertEqual(1,len(images));self.assertEqual(len(SCREENSHOTS)-1,len(missing))
            with self.assertRaises(RuntimeError):collect_ui_images(pull,'fixture',Path(temp),True)

    def test_thread_probe_has_fixed_roles_and_code_frames_without_runtime_identifiers(self):
        from run_android_laboratories import controlled_thread_probe
        probe=dict(case=STABILITY_CASE,phase='ENTRY',threads=[dict(role='MAIN',state='RUNNABLE',frames=['android.os.BinderProxy#transactNative','OTHER'])])
        self.assertEqual(probe,controlled_thread_probe(json.dumps(probe)))
        for bad in [dict(probe,serial='private'),dict(probe,case='private/path'),dict(probe,phase='private'),dict(probe,threads=probe['threads']*4),dict(probe,threads=[dict(role='MAIN',state='RUNNABLE',frames=['/private/video.mp4'])])]:
            self.assertIsNone(controlled_thread_probe(json.dumps(bad)))

    def test_progress_status_preserves_inflight_and_bounded_probe_at_deadline(self):
        probe=dict(case=STABILITY_CASE,phase='ENTRY',threads=[dict(role='TEST',state='WAITING',frames=['android.app.Instrumentation#waitForIdleSync'])])
        raw=f'INSTRUMENTATION_STATUS: numtests=1\nINSTRUMENTATION_STATUS: class=com.precisioncam.app.ObsidianUiTest\nINSTRUMENTATION_STATUS: test={STABILITY_CASE}\nINSTRUMENTATION_STATUS_CODE: 1\n'
        raw+=f'INSTRUMENTATION_STATUS: class=com.precisioncam.app.ObsidianUiTest\nINSTRUMENTATION_STATUS: test={STABILITY_CASE}\nINSTRUMENTATION_STATUS: p24_step=portrait:video_bind\nINSTRUMENTATION_STATUS_CODE: 2\n'
        raw+=(f'INSTRUMENTATION_STATUS: p25_thread_probe={json.dumps(probe)}\nINSTRUMENTATION_STATUS_CODE: 2\n')*8
        result=deadline_summary(raw,240)
        self.assertEqual(STABILITY_CASE,result['last_inflight']['test']);self.assertEqual('portrait:video_bind',result['last_test_step'])
        self.assertEqual([probe]*4,result['thread_probes']);self.assertEqual('BLOCKED',result['status'])
        self.assertEqual(0,result['total'])
        wrong=dict(probe,case='silentVideoPauseResumeFinalizeAndPhotoReturnUseSeparateSessions')
        raw+=f'INSTRUMENTATION_STATUS: p25_thread_probe={json.dumps(wrong)}\nINSTRUMENTATION_STATUS_CODE: 2\n'
        self.assertEqual([probe]*4,deadline_summary(raw,240)['thread_probes'])

    def test_binding_trace_is_bounded_typed_and_has_no_identifiers(self):
        from run_android_laboratories import controlled_binding_trace
        item=dict(sequence=1,attempt=1,generation=2,point='UNBIND_RETURN',mode='PHOTO',code=None,width=1280,height=960,candidate=0,retry=False,native_state='CLOSED',camera_ordinal=0)
        self.assertEqual([item],controlled_binding_trace(json.dumps([item])))
        for bad in [[dict(item,camera_id='private')],[dict(item,point='private path')],[dict(item,generation=True)],[dict(item,native_state=[])],[dict(item,point=[])],[item]*65]:
            self.assertIsNone(controlled_binding_trace(json.dumps(bad)))

    def test_legacy_uri_probe_never_exports_a_locator_or_exception(self):
        v=dict(test='legacy_file_uri_probe',probe_stage='INSPECTION',copied_bytes_equal=True,metadata_equal=None)
        self.assertEqual([v],observations(json.dumps(v)))
        for bad in [dict(v,uri='private'),dict(v,probe_stage='private path')]:
            with self.assertRaises(ValueError): observations(json.dumps(bad))
    def test_failed_runtime_snapshot_accepts_only_fixed_enums_and_booleans(self):
        v=dict(mode='PHOTO',preview='ACTIVE',video_phase='IDLE',video_error='NONE',video_elapsed_ms=0,video_result='NONE',binding_issues=[],capture_in_flight=False,io_busy=False,controls_busy=False,video_storage_busy=False,foreground=True,permission_granted=True)
        self.assertEqual(v,controlled_runtime(json.dumps(v)))
        self.assertIsNone(controlled_runtime(json.dumps(dict(v,token='private'))))
        self.assertIsNone(controlled_runtime(json.dumps(dict(v,video_error='private path'))))
        raw='INSTRUMENTATION_STATUS: p24_runtime='+json.dumps(v)+'\nINSTRUMENTATION_STATUS_CODE: 2\n'+self.output(-2,'FAILURES!!!')
        self.assertEqual(v,summarize(raw)['tests'][0]['runtime_at_failure'])
    def test_binding_issue_history_is_bounded_and_cannot_contain_raw_native_causes(self):
        v=dict(mode='VIDEO',preview='ERROR',video_phase='IDLE',video_error='NONE',video_elapsed_ms=0,video_result='NONE',capture_in_flight=False,io_busy=False,controls_busy=False,video_storage_busy=False,foreground=True,permission_granted=True)
        issue=dict(point='NATIVE_ERROR',mode='VIDEO',preview='BINDING',native_error_code=1)
        self.assertIsNotNone(controlled_runtime(json.dumps(dict(v,binding_issues=[issue]))))
        raw='INSTRUMENTATION_STATUS: p24_runtime='+json.dumps(dict(v,binding_issues=[issue]))+'\nINSTRUMENTATION_STATUS_CODE: 2\n'+self.output()
        self.assertEqual([issue],summarize(raw)['tests'][0]['binding_issues_observed'])
        for issues in [[dict(issue,path='private')], [issue]*9, [dict(issue,native_error_code='private')]]:
            self.assertIsNone(controlled_runtime(json.dumps(dict(v,binding_issues=issues))))
    def test_fixed_ui_progress_survives_nonterminal_status_and_excludes_private_text(self):
        raw = 'INSTRUMENTATION_STATUS: p24_step=landscape:pause\nINSTRUMENTATION_STATUS_CODE: 2\n'+self.output(-2, 'FAILURES!!!')
        self.assertEqual('landscape:pause', summarize(raw)['tests'][0]['last_test_step'])
        unsafe = raw.replace('landscape:pause', 'content://private')
        self.assertNotIn('last_test_step', summarize(unsafe)['tests'][0])
    def test_publication_diagnostics_cannot_export_identifiers_or_raw_stages(self):
        p = dict.fromkeys(('storage_queue_ms','repository_ms','retained_inventory_ms','main_delivery_ms','ack_to_composition_ms','repository_total_ms'), 2.0)
        p.update(durable_acknowledged=True, stages={'READBACK_HASH':{'calls':1,'elapsed_ms':1.0}})
        self.assertEqual(p, publication_profile(p))
        for bad in [dict(p, uri='private'), dict(p, repository_ms=float('nan')), dict(p, stages={'private path':{'calls':1,'elapsed_ms':1}}),dict(p, stages={'SOURCE_HASH':{'calls':True,'elapsed_ms':1}})]:
            with self.assertRaises(ValueError): publication_profile(bad)
    def test_callback_delivery_rejects_unqualified_scope_and_clock_values(self):
        c=dict(intervals=2,rejected_timestamps=0,median_gap_ms=16,p95_gap_ms=17,max_gap_ms=20)
        d=dict(samples=2,rejected=0,p95_dispatch_lag_ms=2,max_callback_gap_ms=20,cpu_during_max_gap_ms=3,dispatch_lag_at_max_gap_ms=2,max_gap_scope='since_session_monitor_reset')
        item=dict(phase='preview-without-shutter',ui_callback_cadence=c,preview_result_cadence=c,callback_delivery=d)
        self.assertEqual([item],observations(json.dumps(item)))
        for bad in [dict(d,serial='private'),dict(d,p95_dispatch_lag_ms=-1),dict(d,max_gap_scope='private scene')]:
            with self.assertRaises(ValueError): observations(json.dumps(dict(item,callback_delivery=bad)))
    def test_viewfinder_reliefs_are_the_names_the_app_knows(self):
        c=dict(intervals=2,rejected_timestamps=0,median_gap_ms=16,p95_gap_ms=17,max_gap_ms=20)
        item=dict(phase='preview-without-shutter',ui_callback_cadence=c,preview_result_cadence=c,given_up_for_flow=[])
        for good in [[],['QUICK_LIGHT','LIGHT_SESSION']]:
            self.assertEqual([dict(item,given_up_for_flow=good)],observations(json.dumps(dict(item,given_up_for_flow=good))))
        for bad in [None,'QUICK_LIGHT',['private scene'],['QUICK_LIGHT','QUICK_LIGHT'],[1],[[]]]:
            with self.assertRaises(ValueError): observations(json.dumps(dict(item,given_up_for_flow=bad)))
        source=(Path(__file__).parents[1]/'core/contracts/src/main/kotlin/com/precisioncam/core/camera/ViewfinderPace.kt').read_text()
        body=re.sub(r'/\*.*?\*/','',source.split('enum class PaceRelief {')[1].split('}')[0],flags=re.S)
        self.assertEqual(PACE_RELIEFS,{name.strip() for name in body.split(',') if name.strip()})
    def test_stability_repeat_requires_exact_executed_case(self):
        raw = self.output().replace('test=case', 'test='+STABILITY_CASE)
        self.assertEqual('PASS', stability_result(raw)['status'])
        self.assertEqual('FAIL', stability_result(self.output())['status'])
    def test_stability_repeat_cannot_treat_skip_as_pass(self):
        raw = self.output(-3).replace('test=case', 'test='+STABILITY_CASE)
        self.assertEqual('FAIL', stability_result(raw)['status'])
        self.assertEqual('FAIL', stability_result('')['status'])
    def test_failure_retains_only_project_source_site_without_raw_diagnostics(self):
        raw = ('INSTRUMENTATION_STATUS: numtests=1\n'
            'INSTRUMENTATION_STATUS: class=com.precisioncam.app.ObsidianUiTest\n'
            'INSTRUMENTATION_STATUS: test=case\n'
            'INSTRUMENTATION_STATUS: stack=java.lang.AssertionError: secret /sdcard/private.jpg\n'
            ' at third.party.Class.method(Unknown.java:123)\n'
            ' at com.precisioncam.app.ObsidianUiTest.find(ObsidianUiTest.kt:60)\n'
            'INSTRUMENTATION_STATUS_CODE: -2\nFAILURES!!!\n')
        result = summarize(raw)
        self.assertEqual('FAIL', result['status'])
        self.assertEqual({'class':'com.precisioncam.app.ObsidianUiTest','method':'find','source_file':'ObsidianUiTest.kt','line':60}, result['tests'][0]['failure_site'])
        self.assertNotIn('secret', str(result)); self.assertNotIn('/sdcard', str(result))
        self.assertNotIn('third.party', str(result))
    def test_source_site_is_not_carried_to_a_later_pass(self):
        raw = ('INSTRUMENTATION_STATUS: stack=private\n'
               ' at com.precisioncam.app.ObsidianUiTest.find(ObsidianUiTest.kt:60)\n'
               'INSTRUMENTATION_STATUS_CODE: 1\n') + self.output()
        self.assertNotIn('failure_site', summarize(raw)['tests'][0])
    def output(self, code=0, end='OK (1 test)', count=1):
        return f'INSTRUMENTATION_STATUS: numtests={count}\nINSTRUMENTATION_STATUS: class=com.precisioncam.test\nINSTRUMENTATION_STATUS: test=case\nINSTRUMENTATION_STATUS_CODE: {code}\n{end}\n'
    def test_exit_zero_from_adb_cannot_mask_junit_failure(self):
        self.assertEqual('PASS',summarize(self.output())['status'])
        self.assertEqual('FAIL',summarize(self.output(-2,'FAILURES!!!'))['status'])
        self.assertEqual('FAIL',summarize(self.output(0,'Process crashed'))['status'])
    def test_a_crash_names_only_its_exception_class(self):
        crash = 'INSTRUMENTATION_RESULT: shortMsg='
        self.assertEqual('java.lang.OutOfMemoryError', summarize(self.output(-2, crash+'java.lang.OutOfMemoryError'))['process_crash'])
        self.assertNotIn('process_crash', summarize(self.output(-2, crash+'java.lang.Exception: /data/private name')))
        self.assertNotIn('process_crash', summarize(self.output()))
    def test_fixture_memory_keeps_numbers_only(self):
        self.assertEqual({'heapgrowthlimit_mb': 192, 'heapsize_mb': 512, 'MemTotal_mb': 2000, 'MemAvailable_mb': None},
            fixture_memory('[dalvik.vm.heapgrowthlimit]: [192m]\n[dalvik.vm.heapsize]: [512m]\n[ro.serialno]: [secret]', 'MemTotal:  2048000 kB\n'))
        self.assertEqual('FAIL',summarize(self.output(count=2))['status'])
    def test_assumption_exclusions_are_not_passes_or_failures(self):
        for code in [-3,-4]:
            result=summarize(self.output(code));self.assertEqual(0,result['passed']);self.assertEqual(0,result['failed']);self.assertEqual(1,result['not_run'])
    def test_incomplete_or_empty_instrumentation_is_never_pass(self):
        self.assertEqual('FAIL',summarize('')['status'])
        self.assertEqual('FAIL',summarize(self.output(1))['status'])
    def test_unknown_diagnostic_fields_and_controls_are_rejected(self):
        for data in ['{"control":"identity","serial_number":"private"}','{"control":"trained_model"}']:
            with self.assertRaises(ValueError):observations(data)
        self.assertEqual([{'control':'identity','photographic_enhancement':False}],observations('---- beginning\n{"control":"identity","photographic_enhancement":false}'))
    def test_deadline_preserves_completed_cases_and_only_controlled_progress(self):
        partial = self.output(end='', count=2) + ('INSTRUMENTATION_STATUS: class=com.precisioncam.app.ObsidianUiTest\n'
            'INSTRUMENTATION_STATUS: test=doubleFontScaleKeepsShutterAndSheetDismissAccessible\n'
            'INSTRUMENTATION_STATUS: stack=private path and raw diagnostics\nINSTRUMENTATION_STATUS_CODE: 1\n')
        result = deadline_summary(partial.encode(), 600)
        self.assertEqual(1, result['passed']); self.assertEqual('BLOCKED', result['status'])
        self.assertFalse(result['complete']); self.assertEqual(600, result['deadline_seconds'])
        self.assertEqual({'class':'com.precisioncam.app.ObsidianUiTest','test':'doubleFontScaleKeepsShutterAndSheetDismissAccessible'}, result['last_inflight'])
        self.assertNotIn('private path', str(result))
        unsafe = partial.replace('doubleFontScaleKeepsShutterAndSheetDismissAccessible','private/path')
        self.assertIsNone(deadline_summary(unsafe, 600)['last_inflight'])
    def test_deadline_cannot_promote_a_complete_trailer_or_empty_output_to_pass(self):
        for raw in [self.output(), b'', None]:
            result = deadline_summary(raw, 600)
            self.assertEqual('BLOCKED', result['status']); self.assertFalse(result['complete'])
    def test_cadence_is_numeric_bounded_schema_without_identifiers(self):
        cadence = dict(intervals=20,rejected_timestamps=0,median_gap_ms=16.7,p95_gap_ms=20.0,max_gap_ms=22.0)
        item = dict(phase='preview-without-shutter',ui_callback_cadence=dict(cadence),preview_result_cadence=dict(cadence))
        self.assertEqual([item],observations(json.dumps(item)))
        for bad in [dict(cadence,serial='private'),dict(cadence,intervals=True),dict(cadence,p95_gap_ms=float('nan')),dict(cadence,max_gap_ms=-1)]:
            with self.assertRaises(ValueError):observations(json.dumps(dict(item,ui_callback_cadence=bad)))
        with self.assertRaises(ValueError):observations(json.dumps(dict(item,phase='private scene')))
    def test_screenshots_require_the_fixed_ci_virtual_scene(self):
        self.assertTrue(ui_capture_allowed(True,'precision_p112','emulated','p2',False))
        for args in [(False,'precision_p112','emulated','p2',False),(True,'PrecisionCam_P2_API29','emulated','p2',False),(True,'precision_p112','environment','p2',False),(True,'precision_p112','unknown','p2',False),(True,'precision_p112','emulated','p1',False),(True,'precision_p112','emulated','p2',True)]:
            self.assertFalse(ui_capture_allowed(*args))
